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
    public enum Kind { HEADING, PARAGRAPH, LIST, VERSE, EQUATION, TABLE, CLOCKS }
    public static final class Block {
        public final Kind kind;
        public final String text;
        public final List<List<String>> rows;
        public String displayText() {
            return kind == Kind.PARAGRAPH ? SmartOcrText.paragraph(text)
                    : kind == Kind.HEADING ? SmartOcrText.correct(text) : text;
        }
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
    private static final Pattern PRINTED_HEADING = Pattern.compile("(?iu)^(?:[IVXLCDM]{1,7}\\.\\s+[^।!?]{2,100}|(?:अभ्यास[-– ]?कार्य|पुनरावृत्तिः|Revision|Exercise|Summary|Key points)(?:\\s*[:ः])?|\\([A-Z][a-zA-Z :–-]{3,65}\\))$");
    private static final Pattern LIST = Pattern.compile("^\\s*(?:[0-9०-९]+[.)।:]|[•●▪]|[-–]|\\([a-zA-Zक-ह]\\))\\s+.+");
    private static List<String> cells(String line) {
        String value = line.trim();
        String[] split;
        boolean explicit = line.indexOf('\t') >= 0;
        if (explicit) split = line.split("\\t", -1);
        else if (value.contains("|")) {
            if (value.startsWith("|")) value = value.substring(1);
            if (value.endsWith("|")) value = value.substring(0, value.length() - 1);
            split = value.split("\\|", -1);
        } else return Collections.emptyList();
        if (split.length < 2 || split.length > 12) return Collections.emptyList();
        ArrayList<String> result = new ArrayList<>();
        int nonempty = 0;
        for (String cell : split) {
            if (!cell.trim().isEmpty()) nonempty++;
            else if (!explicit) return Collections.emptyList();
            result.add(cell.trim());
        }
        if (nonempty < 2) return Collections.emptyList();
        return Collections.unmodifiableList(result);
    }
    private static List<String> legacyCells(String line) {
        if (line.indexOf('\t') >= 0 || line.indexOf('|') >= 0) return Collections.emptyList();
        String[] values = line.trim().split(" {2,}", -1);
        if (values.length < 3 || values.length > 12) return Collections.emptyList();
        ArrayList<String> result = new ArrayList<>();
        boolean compact = false;
        for (String value : values) {
            String cell = value.trim();
            if (cell.isEmpty() || cell.length() > 45 || cell.endsWith("।")) return Collections.emptyList();
            compact |= cell.length() <= 6;
            result.add(cell);
        }
        return compact ? Collections.unmodifiableList(result) : Collections.emptyList();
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
            int clockEnd = SmartOcrText.clockCaptionEnd(lines, i);
            if (clockEnd >= i) {
                List<List<String>> clocks = new ArrayList<>(SmartOcrText.captionRow(lines[clockEnd]));
                int end = clockEnd + 1;
                // Some OCR engines split the last caption into a separate line.
                while (end < lines.length && clocks.size() < 6) {
                    int hour = SmartOcrText.captionHour(lines[end]);
                    if (hour < 0) break;
                    final String time = hour + ":00";
                    if (clocks.stream().anyMatch(row -> row.get(1).equals(time))) break;
                    clocks.add(Arrays.asList(lines[end].trim(), time)); end++;
                }
                out.add(new Block(Kind.CLOCKS, String.join("\n", Arrays.copyOfRange(lines, i, end)), clocks));
                i = end; continue;
            }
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
                if (rows.size() > 1 && rows.stream().anyMatch(row -> row.stream().noneMatch(String::isEmpty))) {
                    out.add(new Block(Kind.TABLE, String.join("\n", Arrays.copyOfRange(lines, i, j)), rows));
                    i = j; continue;
                }
            }
            List<String> legacy = legacyCells(line);
            if (!legacy.isEmpty()) {
                List<List<String>> aligned = new ArrayList<>();
                int end = i;
                while (end < lines.length) {
                    List<String> row = legacyCells(lines[end]);
                    if (row.size() != legacy.size()) break;
                    aligned.add(row);
                    end++;
                }
                if (aligned.size() >= 3) {
                    out.add(new Block(Kind.TABLE, String.join("\n", Arrays.copyOfRange(lines, i, end)), aligned));
                    i = end; continue;
                }
            }
            Kind kind = classify(line);
            int j = i + 1;
            if (kind == Kind.PARAGRAPH) {
                while (j < lines.length && !lines[j].trim().isEmpty()
                        && SmartOcrText.clockCaptionEnd(lines, j) < 0
                        && cells(lines[j]).isEmpty() && legacyCells(lines[j]).isEmpty() && classify(lines[j]) == Kind.PARAGRAPH) j++;
            }
            out.add(new Block(kind, String.join("\n", Arrays.copyOfRange(lines, i, j)), Collections.emptyList()));
            i = j;
        }
        return new Document(source, out);
    }
    private static Kind classify(String line) {
        String text = line.trim();
        if (HEADING.matcher(text).matches() || PRINTED_HEADING.matcher(text).matches()) return Kind.HEADING;
        if (LIST.matcher(text).matches()) return Kind.LIST;
        if (text.endsWith("॥")) return Kind.VERSE;
        if (text.contains("=") && text.matches(".*[0-9०-९+×÷−^²³].*")) return Kind.EQUATION;
        return Kind.PARAGRAPH;
    }
    public static String html(String raw) {
        StringBuilder result = new StringBuilder();
        for (Block block : parse(raw).blocks) {
            if (block.kind == Kind.CLOCKS) {
                result.append("<p>Clock times from captions — verify against original diagram.</p><div class=\"ocr-table\"><table>");
                for (int start = 0; start < block.rows.size(); start += 3) {
                    result.append("<tr>");
                    for (int i = start; i < Math.min(start + 3, block.rows.size()); i++) {
                        List<String> row = block.rows.get(i);
                        result.append("<td>").append(clockSvg(Integer.parseInt(row.get(1).split(":")[0])))
                                .append("<br>").append(escape(row.get(0))).append("<br>")
                                .append(escape(row.get(1))).append("</td>");
                    }
                    result.append("</tr>");
                }
                result.append("</table></div><details><summary>Raw OCR of diagram</summary><pre>")
                        .append(escape(block.text)).append("</pre></details>");
            } else if (block.kind == Kind.TABLE) {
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
                        .append(escape(block.displayText())).append("</").append(tag).append(">");
            }
        }
        return result.toString();
    }
    public static String enhancedText(String raw) {
        List<String> parts = new ArrayList<>();
        for (Block block : parse(raw).blocks) parts.add(block.displayText());
        return String.join("\n\n", parts);
    }
    private static String clockSvg(int hour) {
        StringBuilder svg = new StringBuilder("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 100 100\" width=\"82\" height=\"82\" role=\"img\" aria-label=\"Caption-derived clock\">"
                + "<circle cx=\"50\" cy=\"50\" r=\"46\" fill=\"#d8b483\"/><circle cx=\"50\" cy=\"50\" r=\"41\" fill=\"#fff8e8\"/>");
        for (int i=1;i<=12;i++) {
            double a=i*Math.PI/6;
            svg.append("<text text-anchor=\"middle\" font-size=\"9\" fill=\"#493b30\" x=\"")
                    .append(Math.round(50+33*Math.sin(a))).append("\" y=\"")
                    .append(Math.round(53-33*Math.cos(a))).append("\">").append(i).append("</text>");
        }
        double angle=hour*Math.PI/6;
        return svg.append("<path stroke=\"#493b30\" stroke-width=\"3\" stroke-linecap=\"round\" d=\"M50 50 L")
                .append(Math.round(50+21*Math.sin(angle))).append(" ").append(Math.round(50-21*Math.cos(angle)))
                .append(" M50 50 L50 23\"/><circle cx=\"50\" cy=\"50\" r=\"3\" fill=\"#493b30\"/></svg>").toString();
    }
    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }
}
