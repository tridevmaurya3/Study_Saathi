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
    public enum Kind { HEADING, PARAGRAPH, LIST, VERSE, EQUATION, TABLE, CLOCKS, QUESTION, OPTIONS, NOTE, ACTIVITY, DEFINITION, CAPTION }
    public static final class Block {
        public final Kind kind;
        public final String text;
        public final List<List<String>> rows;
        public String displayText() {
            return kind == Kind.PARAGRAPH ? SmartOcrText.paragraph(text)
                    : kind == Kind.HEADING ? SmartOcrText.correct(text) : text;
        }
        /** Display-only formatting: never spell-correct accepted source or change symbols. */
        public String readingText() {
            if (kind == Kind.HEADING) return text.replaceFirst("^#{1,6}\\s+", "");
            return text;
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
    private static final Pattern OPTION = Pattern.compile("(?u)(?:^|\\s)(?:\\([a-dA-Dक-घ]\\)|[a-dA-Dक-घ][.)])\\s+");
    private static final Pattern NUMBERED_QUESTION = Pattern.compile("(?iu)^\\s*(?:Q\\.?\\s*)?[0-9०-९]+[.)।:]\\s+.+");
    private static final Pattern QUESTION_VERB = Pattern.compile("(?iu)^(?:Q\\.?\\s*)?[0-9०-९]+[.)।:]\\s+(?:what|which|why|how|when|where|who|define|describe|explain|write|name|list|identify|choose|find|solve|state|give|fill|match|क्यों|क्या|कौन|कैसे|कब|कहाँ|लिखिए|बताइए|समझाइए|कीजिए|किम्|कः|का|कुत्र|कदा|कथम्|लिखत|वदत)(?:\\s|[?।]).*");
    private static final Pattern NOTE = Pattern.compile("(?iu)^(?:note|remember|good to know|did you know|important|in brief|ध्यान दें|विशेष|नोट|स्मरणीय|महत्त्वपूर्ण)\\s*(?:[:：–-].*|$)");
    private static final Pattern ACTIVITY = Pattern.compile("(?iu)^(?:activity|experiment|project|example|aim|materials required|procedure|observations?|conclusion|क्रियाकलाप|गतिविधि|प्रयोग|उदाहरण|उद्देश्य|सामग्री|विधि|अवलोकन|निष्कर्ष)\\b(?:\\s+[0-9०-९]+)?(?:\\s*[:：–-].*|\\s+.*|$)");
    private static final Pattern CAPTION = Pattern.compile("(?iu)^(?:fig(?:ure)?\\.?|diagram|चित्र|आकृति)\\s*[0-9०-९]+(?:[.:-][0-9०-९]+)*(?:\\s+.*|$)");
    private static final Pattern DEFINITION = Pattern.compile("(?u)^[\\p{L}\\p{M}][\\p{L}\\p{M} /()-]{0,38}[:：]\\s+\\S.*");
    private static final Pattern TITLE_CASE = Pattern.compile("(?u)^[\\p{Lu}][\\p{L}\\p{M}’-]*(?:\\s+(?:[\\p{Lu}][\\p{L}\\p{M}’-]*|of|the|and|from|in|for|to|a|an|on|with|or)){1,9}$");
    private static boolean headingCase(String value) {
        if (value.length() > 90 || value.matches(".*[.!?।॥:：=|].*")) return false;
        int upper = 0, lower = 0;
        for (int i=0; i<value.length(); i++) {
            char ch = value.charAt(i);
            if (Character.isUpperCase(ch)) upper++;
            else if (Character.isLowerCase(ch)) lower++;
        }
        return (upper >= 4 && lower == 0) || TITLE_CASE.matcher(value).matches();
    }
    private static List<String> options(String line) {
        String v = line.trim();
        java.util.regex.Matcher m = OPTION.matcher(v);
        if (!m.find() || m.start() != 0) return Collections.emptyList();
        ArrayList<Integer> starts = new ArrayList<>();
        starts.add(m.start());
        while (m.find()) starts.add(m.start());
        ArrayList<String> result = new ArrayList<>();
        for (int i=0; i<starts.size(); i++)
            result.add(v.substring(starts.get(i), i+1<starts.size()?starts.get(i+1):v.length()).trim());
        return result;
    }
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
                    final String time = SmartOcrText.captionTime(lines[end]);
                    if (time == null) break;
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
            List<String> firstOptions = options(line);
            if (!firstOptions.isEmpty()) {
                ArrayList<String> all = new ArrayList<>(firstOptions);
                int end = i + 1;
                while (end < lines.length && all.size() < 16) {
                    List<String> next = options(lines[end]);
                    if (next.isEmpty()) break;
                    all.addAll(next); end++;
                }
                List<List<String>> rows = new ArrayList<>();
                for (int k=0; k<all.size(); k+=2) rows.add(new ArrayList<>(all.subList(k,Math.min(k+2,all.size()))));
                out.add(new Block(Kind.OPTIONS, String.join("\n", Arrays.copyOfRange(lines,i,end)), rows));
                i=end; continue;
            }
            Kind kind = classify(line);
            int j = i + 1;
            if (kind == Kind.PARAGRAPH && !standaloneNumeric(line)) {
                while (j < lines.length && !lines[j].trim().isEmpty()
                        && !standaloneNumeric(lines[j]) && SmartOcrText.clockCaptionEnd(lines, j) < 0
                        && cells(lines[j]).isEmpty() && legacyCells(lines[j]).isEmpty() && classify(lines[j]) == Kind.PARAGRAPH) j++;
            }
            out.add(new Block(kind, String.join("\n", Arrays.copyOfRange(lines, i, j)), Collections.emptyList()));
            i = j;
        }
        return new Document(source, out);
    }
    private static boolean standaloneNumeric(String line) {
        return line.trim().matches("[0-9०-९]+(?:[ :.,/-][0-9०-९]+)*");
    }
    private static Kind classify(String line) {
        String text = line.trim();
        if (HEADING.matcher(text).matches() || PRINTED_HEADING.matcher(text).matches()
                || text.matches("^\\([A-Za-z][^()]{2,95}\\)\\s*[0-9०-९]*$")) return Kind.HEADING;
        if (CAPTION.matcher(text).matches()) return Kind.CAPTION;
        if (NOTE.matcher(text).matches()) return Kind.NOTE;
        if (ACTIVITY.matcher(text).matches()) return Kind.ACTIVITY;
        if (NUMBERED_QUESTION.matcher(text).matches() && (text.endsWith("?") || QUESTION_VERB.matcher(text).matches())) return Kind.QUESTION;
        if (!options(text).isEmpty()) return Kind.OPTIONS;
        if (LIST.matcher(text).matches()) return Kind.LIST;
        if (text.endsWith("॥") || text.endsWith("।") && text.matches(".*\\b[0-9०-९]+\\s*॥")) return Kind.VERSE;
        if ((text.contains("=") || text.contains("→") || text.contains("⇌")) && text.matches(".*[0-9०-९+×÷−^²³₀-₉].*")) return Kind.EQUATION;
        if (DEFINITION.matcher(text).matches()) return Kind.DEFINITION;
        if (headingCase(text)) return Kind.HEADING;
        return Kind.PARAGRAPH;
    }
    public static String html(String raw) {
        StringBuilder result = new StringBuilder();
        for (Block block : parse(com.tridev.studysaathi.data.ai.LearningDisplayText.clean(raw)).blocks) {
            if (block.kind == Kind.CLOCKS) {
                result.append("<p>Unverified OCR clock captions — verify against original diagram.</p><div class=\"ocr-table\"><table>");
                for (int start = 0; start < block.rows.size(); start += 3) {
                    result.append("<tr>");
                    for (int i = start; i < Math.min(start + 3, block.rows.size()); i++) {
                        List<String> row = block.rows.get(i);
                        result.append("<td>").append(escape(row.get(0))).append("<br>")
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
                    for (String cell : row) result.append("<td>").append(inlineHtml(cell)).append("</td>");
                    result.append("</tr>");
                }
                result.append("</table></div>");
            } else if (block.kind == Kind.OPTIONS) {
                result.append("<div class=\"ocr-options\">");
                for (List<String> row : block.rows) {
                    result.append("<div>");
                    for (String option : row) result.append("<span>").append(inlineHtml(option)).append("</span> ");
                    result.append("</div>");
                }
                result.append("</div>");
            } else {
                String tag = block.kind == Kind.HEADING ? "h3" : "p";
                result.append("<").append(tag).append(" class=\"ocr-").append(block.kind.name().toLowerCase(java.util.Locale.ROOT)).append("\">")
                        .append(inlineHtml(block.readingText())).append("</").append(tag).append(">");
            }
        }
        return result.toString();
    }
    private static String inlineHtml(String source) {
        StringBuilder html = new StringBuilder();
        for (com.tridev.studysaathi.data.ai.LearningDisplayText.Run run :
                com.tridev.studysaathi.data.ai.LearningDisplayText.runs(source)) {
            if (run.bold) html.append("<strong>");
            if (run.italic) html.append("<em>");
            html.append(escape(run.text));
            if (run.italic) html.append("</em>");
            if (run.bold) html.append("</strong>");
        }
        return html.toString();
    }
    public static String enhancedText(String raw) {
        List<String> parts = new ArrayList<>();
        for (Block block : parse(raw).blocks) parts.add(block.displayText());
        return String.join("\n\n", parts);
    }
    /** Persist only evidence-backed formatting/fixes. Keep every original separator,
     * ambiguous clock fragment, table cell and exercise blank in the stored text. */
    public static String upgradeStoredText(String raw) {
        if (raw == null || raw.isEmpty()) return raw == null ? "" : raw;
        String normalized = raw.replace("\r\n", "\n").replace('\r', '\n');
        StringBuilder out = new StringBuilder();
        int at=0;
        for (Block b:parse(normalized).blocks) {
            int pos=normalized.indexOf(b.text,at);
            if (pos<0) return raw;
            out.append(normalized,at,pos).append(b.displayText());
            at=pos+b.text.length();
        }
        out.append(normalized.substring(at));
        return out.toString();
    }

    /** Only accept a new image OCR if it preserves all prior significant tokens
     * in order, has modest additional coverage, and does not discard exercise blanks.
     * No claim of full recognition accuracy is made by this heuristic. */
    public static String selectAutomaticReread(String saved,String fresh) {
        String old=upgradeStoredText(saved), candidate=upgradeStoredText(fresh);
        if(candidate.trim().isEmpty()) return old;
        if(old.trim().isEmpty()) return candidate;
        if(old.contains("॥") || old.matches("(?s).*_{2,}.*") || old.contains("\t")) return old;
        List<String> a=wordTokens(old), b=wordTokens(candidate);
        if(a.size()<8 || b.size()<a.size() || b.size()>a.size()+Math.max(3,a.size()/5)) return old;
        int i=0;
        for(String token:b) if(i<a.size() && a.get(i).equals(token)) i++;
        if(i!=a.size()) return old;
        int oldVisual=visualCount(old), newVisual=visualCount(candidate);
        // Keep old text if there is no evidence of improved structure/coverage.
        if(newVisual<oldVisual || (newVisual==oldVisual && b.size()==a.size())) return old;
        return candidate;
    }

    private static int visualCount(String raw) {
        int count=0;
        for(Block b: parse(raw).blocks) if(b.kind==Kind.CLOCKS||b.kind==Kind.TABLE) count+=b.rows.size();
        return count;
    }

    private static List<String> wordTokens(String text) {
        List<String> out=new ArrayList<>();
        java.util.regex.Matcher matcher=Pattern.compile("[\\p{L}\\p{M}\\p{Nd}]+").matcher(text);
        while(matcher.find()) out.add(matcher.group());
        return out;
    }

    private static String clockSvg(String time) {
        String[] parts = time.split(":");
        int hour=Integer.parseInt(parts[0]), minute=Integer.parseInt(parts[1]);
        StringBuilder svg = new StringBuilder("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 100 100\" width=\"82\" height=\"82\" role=\"img\" aria-label=\"Caption-derived clock\">"
                + "<circle cx=\"50\" cy=\"50\" r=\"46\" fill=\"#d8b483\"/><circle cx=\"50\" cy=\"50\" r=\"41\" fill=\"#fff8e8\"/>");
        for (int i=1;i<=12;i++) {
            double a=i*Math.PI/6;
            svg.append("<text text-anchor=\"middle\" font-size=\"9\" fill=\"#493b30\" x=\"")
                    .append(Math.round(50+33*Math.sin(a))).append("\" y=\"")
                    .append(Math.round(53-33*Math.cos(a))).append("\">").append(i).append("</text>");
        }
        double angle=(hour+minute/60d)*Math.PI/6;
        double minuteAngle=minute*Math.PI/30;
        return svg.append("<path stroke=\"#493b30\" stroke-width=\"3\" stroke-linecap=\"round\" d=\"M50 50 L")
                .append(Math.round(50+21*Math.sin(angle))).append(" ").append(Math.round(50-21*Math.cos(angle)))
                .append(" M50 50 L").append(Math.round(50+27*Math.sin(minuteAngle))).append(" ").append(Math.round(50-27*Math.cos(minuteAngle))).append("\"/><circle cx=\"50\" cy=\"50\" r=\"3\" fill=\"#493b30\"/></svg>").toString();
    }
    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }
}
