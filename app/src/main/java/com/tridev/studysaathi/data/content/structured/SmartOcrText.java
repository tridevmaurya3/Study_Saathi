package com.tridev.studysaathi.data.content.structured;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Conservative offline presentation: no guessed words, numbers, or sentence endings. */
public final class SmartOcrText {
    private SmartOcrText() {}
    private static final String[] HOURS = {
        "द्वादशवादनम्", "एकवादनम्", "द्विवादनम्", "त्रिवादनम्", "चतुर्वादनम्",
        "पञ्चवादनम्", "षड्वादनम्", "सप्तवादनम्", "अष्टवादनम्", "नववादनम्",
        "दशवादनम्", "एकादशवादनम्"
    };
    private static final Pattern SENTENCE_END = Pattern.compile(".*[।.!?][’”'\")\\]]*$");
    private static final Pattern PROSE = Pattern.compile(".*\\p{L}.*");
    private static final Pattern DIAL = Pattern.compile("[0-9०-९\\s().|:,'–-]+|[()|Il]{1,3}");

    public static boolean endsSentence(String text) {
        return SENTENCE_END.matcher(text.trim()).matches();
    }
    /** Only collapse line breaks when a block has enough evidence of running prose. */
    public static String paragraph(String raw) {
        String[] lines = raw.split("\\n", -1);
        int words = 0;
        for (String line : lines) {
            if (!PROSE.matcher(line).matches() || line.trim().contains("\t")) return raw;
            words += line.trim().split("\\s+").length;
        }
        // Preserve ambiguous short vocabulary lines, poetry and isolated labels.
        if (words < 8 || raw.contains("॥")) return raw;
        String text = raw.replaceAll("[ \\t]*\\n[ \\t]*", " ")
                .replaceAll(" +([।॥,;!?])", "$1");
        return correct(text);
    }
    /** Only narrowly scoped, unambiguous patterns; never silently correct general Sanskrit inflections. */
    public static String correct(String text) {
        return text.replace("शब्दोके रूप", "शब्दों के रूप")
                .replace("मेध्यम-उतमे पुरुष", "मध्यम-उत्तम पुरुष")
                .replace("मध्यम पुष के लिए", "मध्यम पुरुष के लिए")
                .replaceAll("सभी लिङ्-वचन प्रयो(?![\\p{L}\\p{M}])", "सभी लिङ्ग-वचन प्रयोग");
    }
    public static String hourLabel(int hour) { return HOURS[hour % 12]; }
    /** Caption-derived hour; -1 means unknown. It is not an image/hand recognition result. */
    public static int captionHour(String token) {
        String t = token.trim();
        // Accept the standard Devanagari form only; a missing halant is common OCR loss.
        for (int i=0;i<HOURS.length;i++)
            if (t.equals(HOURS[i]) || t.equals(HOURS[i].substring(0,HOURS[i].length()-1)))
                return i == 0 ? 12 : i;
        return -1;
    }
    public static List<List<String>> captionRow(String line) {
        List<List<String>> row = new ArrayList<>();
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (String token : line.trim().split("\\s+")) {
            int hour = captionHour(token);
            if (hour < 0 || !seen.add(hour)) return java.util.Collections.emptyList();
            row.add(java.util.Arrays.asList(token, hour + ":00"));
        }
        return row.size() >= 3 && row.size() <= 6 ? row : java.util.Collections.emptyList();
    }
    /** A clock-caption row must be preceded by dial-like number fragments.
     * Keep the complete original block, including dial digits, available for raw review.
     */
    public static int clockCaptionEnd(String[] lines, int start) {
        int digits = 0;
        int j = start;
        while (j < lines.length && j < start+18) {
            String line = lines[j].trim();
            if (line.isEmpty()) { j++; continue; }
            if (!DIAL.matcher(line).matches()) break;
            digits += (int) line.chars().filter(Character::isDigit).count();
            j++;
        }
        if (digits < 6 || j >= lines.length || captionRow(lines[j]).isEmpty()) return -1;
        return j;
    }
}
