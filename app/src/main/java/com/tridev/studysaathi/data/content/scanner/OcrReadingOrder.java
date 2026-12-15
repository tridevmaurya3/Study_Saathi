package com.tridev.studysaathi.data.content.scanner;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/** Reconciles the two OCR passes spatially, then joins separated index cells by row. */
final class OcrReadingOrder {
    private static final Pattern DEVANAGARI = Pattern.compile("[\\p{IsDevanagari}&&\\p{L}]");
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
            List<String> lines = new ArrayList<>();
            for (Span span : accepted) lines.add(span.text);
            return String.join("\n", lines);
        }

        List<List<Span>> rows = new ArrayList<>();
        for (Span span : accepted) {
            if (rows.isEmpty() || !sameRow(rows.get(rows.size() - 1).get(0), span)) {
                rows.add(new ArrayList<>());
            }
            rows.get(rows.size() - 1).add(span);
        }
        List<String> lines = new ArrayList<>();
        for (List<Span> row : rows) {
            row.sort(Comparator.comparingInt(span -> span.left));
            List<String> cells = new ArrayList<>();
            for (Span span : row) cells.add(span.text);
            lines.add(String.join("  ", cells));
        }
        return String.join("\n", lines);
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

        Span(String text, int left, int top, int right, int bottom) {
            this.text = text;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        double centerY() { return (top + bottom) / 2.0; }
        int height() { return bottom - top; }
        int width() { return right - left; }
    }
}
