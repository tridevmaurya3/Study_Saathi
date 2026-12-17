package com.tridev.studysaathi.ui;

import java.util.ArrayList;
import java.util.List;

/** Display-only whitespace reflow. The source OCR value is never edited. */
public final class OcrParagraphs {
    private OcrParagraphs() {}
    private static boolean startsSection(String line) {
        return line.matches("(?iu)^(?:अर्थ|विशेष|भावार्थ|अनुवाद|meaning|note|summary|exercise|example|question)\\s*[:：—–-].*")
                || line.matches("^\\s*(?:[0-9०-९]+[.)।:]|[•●▪*]|[-–])\\s+.*")
                || line.matches("^[0-9०-९]+$");
    }
    private static boolean isVerse(String line) {
        return line.endsWith("।") || line.endsWith("॥");
    }
    private static boolean structured(String line) {
        return line.contains("\t") || line.matches(".*\\S {2,}\\S.*") || line.contains("|");
    }
    public static String format(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "";
        String[] lines = raw.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        List<String> output = new ArrayList<>();
        StringBuilder para = new StringBuilder();
        boolean meaning = false;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) { flush(output, para); meaning = false; continue; }
            boolean section = startsSection(line);
            String next = i + 1 < lines.length ? lines[i+1].trim() : "";
            boolean verse = isVerse(line) && (line.endsWith("॥") || (next.matches("^[0-9०-९]+$") && i + 2 < lines.length && lines[i+2].trim().endsWith("॥"))
                    || (!next.isEmpty() && next.endsWith("॥") && para.length() > 0
                    && para.toString().matches("(?s).*[।.!?]$")));
            if (verse) meaning = false;
            boolean shortHeading = (i == 0 || i == 1 && line.startsWith("(") && line.endsWith(")")) && line.length() < 45 && !verse && !section;
            if (section || structured(lines[i]) || shortHeading || verse) {
                flush(output, para);
                if (section && !line.matches("^[0-9०-९]+$")) {
                    meaning = line.matches("(?iu)^(?:अर्थ|भावार्थ|अनुवाद|meaning|विशेष|note).*");
                    para.append(line);
                } else {
                    if (line.matches("^[0-9०-९]+$") && !output.isEmpty() && isVerse(output.get(output.size()-1))) {
                        int last = output.size()-1;
                        output.set(last, line + "  " + output.get(last));
                    } else if (verse && !output.isEmpty() && output.get(output.size()-1).endsWith("।")
                            && !output.get(output.size()-1).endsWith("॥") && line.endsWith("॥")) {
                        int last = output.size()-1;
                        output.set(last, output.get(last) + "\n" + line);
                    } else output.add(structured(lines[i]) ? lines[i] : line);
                }
                continue;
            }
            if (para.length() > 0) para.append(' ');
            para.append(line);
        }
        flush(output, para);
        return String.join("\n\n", output);
    }
    private static void flush(List<String> out, StringBuilder para) {
        if (para.length() != 0) { out.add(para.toString()); para.setLength(0); }
    }
}
