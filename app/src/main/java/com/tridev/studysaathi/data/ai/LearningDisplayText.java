package com.tridev.studysaathi.data.ai;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.ArrayList;
import java.util.List;

/** Presentation only. Never call before evidence validation or persist over original OCR. */
public final class LearningDisplayText {
    private LearningDisplayText() {}
    private static final Pattern MARKER = Pattern.compile(
            "(?i)\\[{1,2}\\s*(?:END_)?VERIFIED_BOOK_PAGE\\b[^\\]]*\\]{1,2}");
    private static final Pattern BROKEN_MARKER = Pattern.compile(
            "(?im)\\[{1,2}\\s*(?:END_)?VERIFIED_BOOK_PAGE\\b[^\\n]*");
    private static final Pattern DIAGNOSTIC = Pattern.compile(
            "(?iu)^\\s*(?:[🔎ⓘ]\\s*)?(?:saved chapter evidence\\b|सेव अध्याय प्रमाण|citation coverage\\b|उद्धरण कवरेज|कवरेज\\s+\\d+/\\d+).*");
    private static final Pattern REFERENCES = Pattern.compile(
            "(?iu)^\\s*(?:#{1,6}\\s*)?(?:\\*\\*)?(?:answer references|उत्तर संदर्भ|उत्तर के संदर्भ)\\s*[:：]?\\s*(?:\\*\\*)?\\s*$");
    private static final Pattern EMPTY_REFERENCE = Pattern.compile(
            "^\\s*(?:[-•]\\s*)?[^:：\\n]{0,120}[:：]\\s*$");
    private static final Pattern EMPHASIS = Pattern.compile(
            "(?<!\\*)\\*\\*(?=\\S)([^*\\n]+?)(?<=\\S)\\*\\*(?!\\*)|(?<!_)__(?=\\S)([^_\\n]+?)(?<=\\S)__(?!_)|(?<![\\p{L}\\p{N}*])\\*(?=\\S)([^*\\n]+?)(?<=\\S)\\*(?![\\p{L}\\p{N}*])");

    public static String clean(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        // Remove internal book marker tokens (including wrapped attributes) but retain actual learning text.
        String source = raw.replace("\r\n", "\n").replace('\r','\n');
        source = source.replaceAll("(?im)^\\s*\\[\\[CHAPTER_SOURCE\\]\\].*$", "");
        source = MARKER.matcher(source).replaceAll("");
        StringBuilder out = new StringBuilder();
        boolean references = false;
        for (String original : source.split("\n", -1)) {
            if (REFERENCES.matcher(original).matches()) { references = true; continue; }
            String stripped = BROKEN_MARKER.matcher(MARKER.matcher(original).replaceAll("")).replaceAll("").trim();
            if (DIAGNOSTIC.matcher(stripped).matches()) {
                if (stripped.contains("did not include an exact page citation") || stripped.contains("exact page citation नहीं आया") || stripped.contains("सटीक पृष्ठ उद्धरण नहीं दिया गया")) {
                    if (out.length()>0) out.append('\n');
                    out.append(stripped.contains("नहीं") ? "इस उत्तर को अपनी पाठ्यपुस्तक से मिलाकर देखें।" : "Check this answer against your textbook.");
                }
                continue;
            }
            if (stripped.isEmpty() && !original.trim().isEmpty()) continue;
            if (references && EMPTY_REFERENCE.matcher(stripped).matches()) continue;
            if (!stripped.isEmpty() && !original.contains("VERIFIED_BOOK_PAGE") && !original.trim().startsWith("-")) references = false;
            if (out.length() > 0) out.append('\n');
            out.append(stripped.isEmpty() ? "" : (stripped.equals(original.trim()) ? original : stripped));
        }
        // Also handle marker attributes wrapped by the model across multiple lines.
        return MARKER.matcher(out.toString()).replaceAll("").replaceAll("\n{3,}", "\n\n").trim();
    }

    public static final class Run {
        public final String text;
        public final boolean bold, italic;
        Run(String text, boolean bold, boolean italic) { this.text=text; this.bold=bold; this.italic=italic; }
    }
    public static List<Run> runs(String text) {
        List<Run> result=new ArrayList<>();
        Matcher matcher=EMPHASIS.matcher(text == null ? "" : text);
        int end=0;
        while(matcher.find()) {
            if(matcher.start()>end) result.add(new Run(text.substring(end,matcher.start()),false,false));
            boolean bold=matcher.group(3)==null;
            result.add(new Run(matcher.group(1)!=null?matcher.group(1):matcher.group(2)!=null?matcher.group(2):matcher.group(3),bold,!bold));
            end=matcher.end();
        }
        if(text!=null && end<text.length()) result.add(new Run(text.substring(end),false,false));
        return result;
    }
    public static String plain(String text) {
        StringBuilder out=new StringBuilder();
        for(Run run:runs(clean(text))) out.append(run.text);
        return out.toString();
    }
}
