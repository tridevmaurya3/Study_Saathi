package com.tridev.studysaathi.data.content.scanner;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/** Reconciles the two OCR passes spatially, then joins separated index cells by row. */
final class OcrReadingOrder {
    private static final Pattern DEVANAGARI = Pattern.compile("[\\p{IsDevanagari}&&\\p{L}]");
    private static final Pattern PAGE_CELL = Pattern.compile("\\p{Nd}{1,4}");
    private static final Comparator<Span> BY_POSITION = Comparator
            .comparingDouble(Span::centerY).thenComparingInt(span -> span.left);

    private OcrReadingOrder() {}

    static String combine(List<Span> latin, List<Span> devanagari, boolean contents) {
        List<Span> preferred = new ArrayList<>();
        for (Span span : devanagari) {
            if (DEVANAGARI.matcher(span.text).find()) preferred.add(span);
        }
        List<Span> accepted = new ArrayList<>(preferred);
        for (Span span : latin) {
            if (!overlapsAny(span, preferred)) accepted.add(span);
        }
        for (Span span : devanagari) {
            if (!overlapsAny(span, accepted)) accepted.add(span);
        }
        accepted.sort(BY_POSITION);
        if (!contents) {
            return structuredChapterLines(accepted);
        }

        double skew = estimateSkew(accepted);
        accepted.sort(Comparator.comparingDouble(span -> span.centerY() - skew * span.centerX()));
        int rightEdge = 0;
        for (Span span : accepted) rightEdge = Math.max(rightEdge, span.right);
        List<Span> pageCells = new ArrayList<>();
        List<List<Span>> rows = new ArrayList<>();
        for (Span span : accepted) {
            if (span.left > rightEdge * .60 && PAGE_CELL.matcher(span.text).matches()) {
                pageCells.add(span);
                continue;
            }
            if (rows.isEmpty() || !sameProjectedRow(rows.get(rows.size() - 1).get(0), span, skew)) {
                rows.add(new ArrayList<>());
            }
            rows.get(rows.size() - 1).add(span);
        }
        attachPageCells(rows, pageCells, skew);
        List<String> lines = new ArrayList<>();
        for (List<Span> row : rows) {
            row.sort(Comparator.comparingInt(span -> span.left));
            List<String> cells = new ArrayList<>();
            for (Span span : row) cells.add(span.text);
            lines.add(String.join("  ", cells));
        }
        return String.join("\n", lines);
    }

    // Accept table-like alignment only when three consecutive rows have matching column starts.
    // All unconfirmed spans remain separate and no text is synthesized.
    private static String structuredChapterLines(List<Span> spans) {
        List<List<Span>> rows = new ArrayList<>();
        double skew = estimateSkew(spans);
        List<Span> ordered = new ArrayList<>(spans);
        ordered.sort(Comparator.comparingDouble(span -> span.centerY() - skew * span.centerX()));
        for (Span span : ordered) {
            if (rows.isEmpty() || !sameProjectedRow(rows.get(rows.size() - 1).get(0), span, skew)) rows.add(new ArrayList<>());
            rows.get(rows.size() - 1).add(span);
        }
        for (List<Span> row : rows) row.sort(Comparator.comparingInt(span -> span.left));
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < rows.size();) {
            List<Span> row = rows.get(i);
            int end = i + 1;
            while (end < rows.size() && sameColumns(row, rows.get(end))) end++;
            if (row.size() >= 2 && end - i >= 3) {
                for (int j = i; j < end; j++) {
                    List<String> cells = new ArrayList<>();
                    for (Span cell : rows.get(j)) cells.add(cell.text);
                    lines.add(String.join("\t", cells));
                }
                i = end;
            } else {
                for (Span cell : row) lines.add(cell.text);
                i++;
            }
        }
        return String.join("\n", lines);
    }

    private static boolean sameColumns(List<Span> a, List<Span> b) {
        if (a.size() < 2 || a.size() != b.size() || a.size() > 12) return false;
        for (int i = 0; i < a.size(); i++) {
            Span x = a.get(i), y = b.get(i);
            if (x.text.length() > 48 || y.text.length() > 48) return false;
            if (Math.abs(x.left - y.left) > Math.max(x.height(), y.height()) * .65) return false;
            if (i > 0 && (x.left <= a.get(i - 1).right || y.left <= b.get(i - 1).right)) return false;
        }
        return true;
    }

    private static double estimateSkew(List<Span> spans) {
        List<Double> slopes = new ArrayList<>();
        for (Span span : spans) {
            if (span.width() >= 5 * span.height() && Math.abs(span.slope) <= .18) {
                slopes.add(span.slope);
            }
        }
        slopes.sort(Double::compare);
        return slopes.isEmpty() ? 0 : slopes.get(slopes.size() / 2);
    }

    private static boolean sameProjectedRow(Span first, Span second, double skew) {
        double separation = (second.centerY() - first.centerY())
                - skew * (second.centerX() - first.centerX());
        return Math.abs(separation) <= Math.max(3, Math.max(first.height(), second.height()) * .52);
    }

    private static void attachPageCells(List<List<Span>> rows, List<Span> pages, double skew) {
        List<List<Span>> matchedRows = new ArrayList<>();
        for (Span page : pages) {
            List<Span> best = null;
            double bestDistance = Double.POSITIVE_INFINITY;
            for (List<Span> row : rows) {
                Span anchor = row.stream().max(Comparator.comparingInt(Span::width)).orElseThrow(
                        IllegalStateException::new);
                if (matchedRows.contains(row) || page.left < anchor.right) continue;
                double slope = anchor.width() >= 5 * anchor.height()
                        && Math.abs(anchor.slope - skew) <= .08 ? anchor.slope : skew;
                double expectedY = anchor.centerY() + slope * (page.centerX() - anchor.centerX());
                double distance = Math.abs(page.centerY() - expectedY);
                if (distance <= Math.max(4, Math.max(page.height(), anchor.height()) * .74)
                        && distance < bestDistance) {
                    best = row;
                    bestDistance = distance;
                }
            }
            if (best != null) {
                best.add(page);
                matchedRows.add(best);
            }
        }
    }

    private static boolean overlapsAny(Span span, List<Span> candidates) {
        for (Span other : candidates) {
            int sharedWidth = Math.min(span.right, other.right) - Math.max(span.left, other.left);
            if (sameRow(span, other) && sharedWidth >= Math.min(span.width(), other.width()) * .55) {
                return true;
            }
        }
        return false;
    }

    private static boolean sameRow(Span first, Span second) {
        double delta = Math.abs(first.centerY() - second.centerY());
        return delta <= Math.max(3, Math.max(first.height(), second.height()) * .52);
    }

    static final class Span {
        final String text;
        final int left;
        final int top;
        final int right;
        final int bottom;
        final double slope;

        Span(String text, int left, int top, int right, int bottom) {
            this(text, left, top, right, bottom, 0);
        }

        Span(String text, int left, int top, int right, int bottom, double slope) {
            this.text = text;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            this.slope = slope;
        }

        double centerX() { return (left + right) / 2.0; }
        double centerY() { return (top + bottom) / 2.0; }
        int height() { return bottom - top; }
        int width() { return right - left; }
    }
}
