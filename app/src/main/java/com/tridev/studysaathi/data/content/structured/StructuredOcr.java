package com.tridev.studysaathi.data.content.structured;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Lossless source plus conservative presentation blocks. No character correction,
 * translation, or invented cells. Ambiguous OCR remains visible as source text.
 */
public final class StructuredOcr {
    private StructuredOcr() {}
    public enum Kind { HEADING, PARAGRAPH, LIST, VERSE, EQUATION, TABLE }
    public static final class Block {
        public final Kind kind;
        public final String text;
        public final List<List<String>> rows;
        private Block(Kind kind, String text, List<List<String>> rows) {
            this.kind = kind;
            this.text = text;
            this.rows = Collections.unmodifiableList(new ArrayList<>(rows));
        }
    }
    public static final class Document {
        public final String raw;
        public final List<Block> blocks;
        private Document(String raw, List<Block> blocks) {
            this.raw = raw;
            this.blocks = Collections.unmodifiableList(blocks);
        }
    }
    private static final Pattern HEADING = Pattern.compile("(?iu)^(?:#{1,6}\\s+.+|Saved chapter page \\d+.*|(?:chapter|section|अध्याय|पाठ|उदाहरण|exercise|अभ्यास|भावार्थ|शब्दार्थ|summary|key points)\\b[^।.!?]{0,65}:?)$");
    private static final Pattern LIST = Pattern.compile("^\\s*(?:[0-9०-९]+[.)।:]|[•●▪]|[-–]|\\([a-zA-Zक-ह]\\))\\s+.+");
    private static List<String> cells(String line) {
        String value = line.trim();
        if (line.contains("\t") && (line.startsWith("\t") || line.endsWith("\t") || line.contains("\t\t"))) return Collections.emptyList();
        String[] split;
        if (value.contains("\t")) split = value.split("\\t", -1);
        else if (value.contains("|")) {
            if (value.startsWith("|")) value = value.substring(1);
            if (value.endsWith("|")) value = value.substring(0, value.length() - 1);
            split = value.split("\\|", -1);
        } else return Collections.emptyList();
        if (split.length < 2 || split.length > 12) return Collections.emptyList();
        ArrayList<String> result = new ArrayList<>();
        for (String cell : split) {
            if (cell.trim().isEmpty()) return Collections.emptyList();
            result.add(cell.trim());
        }
        return Collections.unmodifiableList(result);
    }
    private static boolean markdownSeparator(List<String> row) {
        if (row.isEmpty()) return false;
        for (String cell : row) if (!cell.matches(":?-{3,}:?")) return false;
        return true;
    }
    public static Document parse(String raw) {
        String source = raw == null ? "" : raw;
        String[] lines = source.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        List<Block> out = new ArrayList<>();
        int i = 0;
        while (i < lines.length) {
            String line = lines[i];
            if (line.trim().isEmpty()) { i++; continue; }
            List<String> first = cells(line);
            if (!first.isEmpty() && !markdownSeparator(first)) {
                List<List<String>> rows = new ArrayList<>();
                rows.add(first);
                int j = i + 1;
                if (j < lines.length && cells(lines[j]).size() == first.size() && markdownSeparator(cells(lines[j]))) j++;
                while (j < lines.length) {
                    List<String> row = cells(lines[j]);
                    if (row.size() != first.size() || markdownSeparator(row)) break;
                    rows.add(row);
                    j++;
                }
                if (rows.size() > 1) {
                    out.add(new Block(Kind.TABLE, String.join("\n", Arrays.copyOfRange(lines, i, j)), rows));
                    i = j; continue;
                }
            }
            Kind kind = classify(line);
            int j = i + 1;
            if (kind == Kind.PARAGRAPH) {
                while (j < lines.length && !lines[j].trim().isEmpty()
                        && cells(lines[j]).isEmpty() && classify(lines[j]) == Kind.PARAGRAPH) j++;
            }
            out.add(new Block(kind, String.join("\n", Arrays.copyOfRange(lines, i, j)), Collections.emptyList()));
            i = j;
        }
        return new Document(source, out);
    }
    private static Kind classify(String line) {
        String text = line.trim();
        if (HEADING.matcher(text).matches()) return Kind.HEADING;
        if (LIST.matcher(text).matches()) return Kind.LIST;
        if (text.endsWith("॥")) return Kind.VERSE;
        if (text.contains("=") && text.matches(".*[0-9०-९+×÷−^²³].*")) return Kind.EQUATION;
        return Kind.PARAGRAPH;
    }
    public static String html(String raw) {
        StringBuilder result = new StringBuilder();
        for (Block block : parse(raw).blocks) {
            if (block.kind == Kind.TABLE) {
                result.append("<div class=\"ocr-table\"><table>");
                for (List<String> row : block.rows) {
                    result.append("<tr>");
                    for (String cell : row) result.append("<td>").append(escape(cell)).append("</td>");
                    result.append("</tr>");
                }
                result.append("</table></div>");
            } else {
                String tag = block.kind == Kind.HEADING ? "h3" : "p";
                result.append("<").append(tag).append(" class=\"ocr-").append(block.kind.name().toLowerCase(java.util.Locale.ROOT)).append("\">")
                        .append(escape(block.text)).append("</").append(tag).append(">");
            }
        }
        return result.toString();
    }
    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }
}
