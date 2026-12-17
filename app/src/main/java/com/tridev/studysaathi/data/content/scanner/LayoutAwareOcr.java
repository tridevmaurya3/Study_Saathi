package com.tridev.studysaathi.data.content.scanner;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Spatial grouping of OCR elements; does not infer or correct unread characters. */
final class LayoutAwareOcr {
    private LayoutAwareOcr() {}

    static String format(List<OcrReadingOrder.Span> spans, double skew) {
        List<OcrReadingOrder.Span> sorted = new ArrayList<>(spans);
        sorted.sort(Comparator.comparingDouble(s -> y(s, skew)));
        List<List<OcrReadingOrder.Span>> lines = new ArrayList<>();
        for (OcrReadingOrder.Span s : sorted) {
            List<OcrReadingOrder.Span> row = lines.isEmpty() ? null : lines.get(lines.size() - 1);
            if (row == null || Math.abs(y(s, skew) - medianY(row, skew)) > Math.max(3, medianHeight(row) * .57)) {
                row = new ArrayList<>();
                lines.add(row);
            }
            row.add(s);
        }
        List<Row> rows = new ArrayList<>();
        for (List<OcrReadingOrder.Span> line : lines) rows.add(toRow(line, skew));
        List<String> result = new ArrayList<>();
        for (int i = 0; i < rows.size();) {
            Row seed = rows.get(i);
            if (seed.cells.size() < 2 || seed.cells.size() > 12) {
                appendProse(result, rows, i); i++; continue;
            }
            // Seed may be an incomplete row; look ahead for the richest nearby row.
            Row anchor = seed;
            for (int j = i + 1; j < Math.min(i + 4, rows.size()); j++) {
                Row candidate = rows.get(j);
                if (Math.abs(candidate.y - seed.y) > seed.h * 7) break;
                if (candidate.cells.size() > anchor.cells.size() && candidate.cells.size() <= 12
                        && assign(seed, candidate) != null) anchor = candidate;
            }
            int end = i, full = 0;
            List<String> candidates = new ArrayList<>();
            while (end < rows.size()) {
                Row row = rows.get(end);
                if (end > i && row.y - rows.get(end - 1).y > Math.max(row.h, anchor.h) * 3.4) break;
                String[] mapped = assign(row, anchor);
                if (mapped == null) break;
                if (row.cells.size() == anchor.cells.size()) full++;
                candidates.add(String.join("\t", mapped));
                end++;
            }
            if (candidates.size() >= 3 && full >= 2) {
                result.addAll(candidates); i = end;
            } else {
                appendProse(result, rows, i); i++;
            }
        }
        return String.join("\n", result);
    }

    // Preserve paragraph evidence from original geometry rather than using a hard
    // newline after every printed line. Blank lines are not inserted inside tables.
    private static void appendProse(List<String> result, List<Row> rows, int index) {
        Row row = rows.get(index);
        if (index > 0 && !result.isEmpty()) {
            Row previous = rows.get(index - 1);
            String last = result.get(result.size() - 1);
            double height = Math.max(row.h, previous.h);
            boolean hasProse = last.matches(".*\\p{L}.*") && row.join().matches(".*\\p{L}.*");
            boolean gap = row.y - previous.y > height * 2.25;
            boolean indent = row.cells.get(0).left - previous.cells.get(0).left > height * 1.5
                    && com.tridev.studysaathi.data.content.structured.SmartOcrText.endsSentence(last);
            if (hasProse && !last.contains("\t") && (gap || indent)) result.add("");
        }
        result.add(row.join());
    }

    private static double y(OcrReadingOrder.Span s, double skew) { return s.centerY() - skew * s.centerX(); }
    private static double medianY(List<OcrReadingOrder.Span> row, double skew) {
        double[] values = row.stream().mapToDouble(s -> y(s, skew)).sorted().toArray();
        return values[values.length / 2];
    }
    private static double medianHeight(List<OcrReadingOrder.Span> row) {
        int[] values = row.stream().mapToInt(OcrReadingOrder.Span::height).sorted().toArray();
        return Math.max(1, values[values.length / 2]);
    }
    private static Row toRow(List<OcrReadingOrder.Span> spans, double skew) {
        spans.sort(Comparator.comparingInt(s -> s.left));
        double height = medianHeight(spans);
        Row row = new Row(medianY(spans, skew), height);
        Cell current = null;
        for (OcrReadingOrder.Span span : spans) {
            if (current == null || span.left - current.right > Math.max(4, height * .85)) {
                current = new Cell(span);
                row.cells.add(current);
            } else {
                // Keep punctuation in place, but never manufacture characters.
                current.text += " " + span.text;
                current.right = Math.max(current.right, span.right);
            }
        }
        return row;
    }
    private static String[] assign(Row row, Row anchor) {
        if (row.cells.size() < 2 || row.cells.size() > anchor.cells.size() + 2) return null;
        String[] mapped = new String[anchor.cells.size()];
        Arrays.fill(mapped, "");
        int previous = -1;
        for (Cell cell : row.cells) {
            int best = -1;
            double distance = Double.MAX_VALUE;
            double tolerance = Math.max(row.h, anchor.h) * 1.05;
            // Prefer the left edge when a merged or unusually wide OCR element spans columns.
            for (int j = previous + 1; j < anchor.cells.size(); j++) {
                double difference = Math.abs(cell.left - anchor.cells.get(j).left);
                if (difference < distance) { distance = difference; best = j; }
            }
            if (distance > tolerance) {
                best = -1; distance = Double.MAX_VALUE;
                for (int j = previous + 1; j < anchor.cells.size(); j++) {
                    Cell col = anchor.cells.get(j);
                    double difference = Math.abs((cell.left + cell.right) / 2.0 - (col.left + col.right) / 2.0);
                    if (difference < distance) { distance = difference; best = j; }
                }
            }
            if (best < 0 || distance > tolerance) {
                // Preserve a recognized punctuation-only trailing margin mark instead
                // of breaking an otherwise aligned table or silently dropping it.
                if (previous >= 0 && cell.left > anchor.cells.get(anchor.cells.size() - 1).right
                        && cell.text.matches("[\\p{P}\\p{S}\\s]{1,5}")) {
                    int last = previous;
                    while (last >= 0 && mapped[last].isEmpty()) last--;
                    if (last >= 0) {
                        mapped[last] += " " + cell.text;
                        continue;
                    }
                }
                return null;
            }
            if (cell.text.length() > 72) return null;
            int covered = best;
            while (covered + 1 < anchor.cells.size()
                    && cell.right > anchor.cells.get(covered + 1).left + row.h * .35) covered++;
            // A short merged OCR cell can occupy adjacent columns; retain its text in
            // the first column and leave the covered columns empty. Never split or invent text.
            if (covered > best && (cell.text.length() > 18 || covered - best > 1)) return null;
            mapped[best] = cell.text;
            previous = covered;
        }
        return mapped;
    }
    private static final class Row {
        final double y, h;
        final List<Cell> cells = new ArrayList<>();
        Row(double y, double h) { this.y = y; this.h = h; }
        String join() {
            List<String> text = new ArrayList<>();
            for (Cell c : cells) text.add(c.text);
            return String.join(" ", text);
        }
    }
    private static final class Cell {
        final int left;
        int right;
        String text;
        Cell(OcrReadingOrder.Span s) { left = s.left; right = s.right; text = s.text; }
    }
}
