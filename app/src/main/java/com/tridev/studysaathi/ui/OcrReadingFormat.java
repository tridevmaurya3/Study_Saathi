package com.tridev.studysaathi.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Presentation-only formatting. No OCR correction or guessed page numbers. */
public final class OcrReadingFormat {
    public enum Kind { PAGE, HEADING, CONTENTS, VERSE, MEANING, TEXT }
    public static final class Block {
        public final Kind kind;
        public final String text, detail, number;
        Block(Kind kind, String text, String detail, String number) {
            this.kind = kind; this.text = text; this.detail = detail; this.number = number;
        }
    }

    private static final Pattern PAGE = Pattern.compile("^Saved chapter page \\d+ \\(printed page not verified\\)$");
    private static final Pattern ENTRY = Pattern.compile("^([0-9०-९]+)[.,।)]\\s*(.*)$");
    private static final Pattern NUMBER = Pattern.compile("^[0-9०-९]{1,4}$");
    private static final Pattern TRANSLATION = Pattern.compile("^(.+?)\\s*\\(([^()]+)\\)\\s*$");
    private static final Pattern MEANING = Pattern.compile("^(अर्थ|भावार्थ|Meaning|Translation)\\s*[:：ः—–-]?", Pattern.CASE_INSENSITIVE);
    private OcrReadingFormat() {}

    private static Block entry(String[] lines, int i) {
        Matcher m = ENTRY.matcher(lines[i].trim());
        if (!m.matches()) return null;
        String title = m.group(2).trim();
        int next = i + 1;
        if (title.isEmpty() && next < lines.length) title = lines[next++].trim();
        if (title.isEmpty() || next >= lines.length || !NUMBER.matcher(lines[next].trim()).matches()) return null;
        Matcher translation = TRANSLATION.matcher(title);
        // A bilingual entry is strong evidence for a contents row; never turn ordinary numbered prose into a table.
        if (!translation.matches()) return null;
        return new Block(Kind.CONTENTS, lines[i].trim().replaceFirst("^(.*?[.,।)])(.*)$", "$1").trim() + " " + translation.group(1),
                "(" + translation.group(2) + ")", lines[next].trim());
    }

    public static List<Block> parse(String input) {
        List<Block> result = new ArrayList<>();
        if (input == null || input.isEmpty()) return result;
        String[] lines = input.split("\\r?\\n", -1);
        boolean inContents = false, meaning = false;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) { meaning = false; inContents = false; continue; }
            if (PAGE.matcher(line).matches()) {
                result.add(new Block(Kind.PAGE, line, "", ""));
                inContents = false; meaning = false; continue;
            }
            Block row = entry(lines, i);
            if (row != null) {
                int end = i + (ENTRY.matcher(line).matches() && line.matches("^[0-9०-९]+[.,।)]\\s*$") ? 2 : 1);
                // Require a run of at least two rows unless already in a recognized contents table.
                if (inContents || (end + 1 < lines.length && entry(lines, end + 1) != null)) {
                    if (!inContents) {
                        String heading = row.text.matches(".*[\\u0900-\\u097f].*") ? "विषय-सूची" : "Contents";
                        result.add(new Block(Kind.HEADING, heading, heading.equals("Contents") ? "" : "Contents", ""));
                    }
                    result.add(row); i = end; inContents = true; meaning = false; continue;
                }
            }
            inContents = false;
            if (line.matches("(?i)^(विषय[- ]?सूची|पाठ[- ]?सूची|contents|table of contents)$")) {
                result.add(new Block(Kind.HEADING, line, "", "")); inContents = true; meaning = false; continue;
            }
            if (line.length() <= 65 && i + 1 < lines.length && lines[i+1].trim().matches("^\\([^()]+\\)$")) {
                result.add(new Block(Kind.HEADING, line, lines[++i].trim(), "")); meaning = false; continue;
            }
            if (MEANING.matcher(line).find()) meaning = true;
            boolean verse = line.matches(".*[।॥]$") && line.matches(".*[\\u0900-\\u097f].*")
                    && !MEANING.matcher(line).find()
                    && (line.endsWith("॥") || line.endsWith("।।")
                        || (i + 2 < lines.length && NUMBER.matcher(lines[i + 1].trim()).matches()
                            && lines[i + 2].trim().matches(".*[।॥]$"))
                        || (!meaning && line.endsWith("ः।")));
            if (verse) meaning = false;
            Kind kind = verse ? Kind.VERSE : meaning ? Kind.MEANING : Kind.TEXT;
            result.add(new Block(kind, line, "", ""));
        }
        List<Block> grouped = new ArrayList<>();
        for (int i = 0; i < result.size(); i++) {
            Block first = result.get(i);
            if (first.kind == Kind.VERSE && i + 2 < result.size()
                    && NUMBER.matcher(result.get(i + 1).text).matches()
                    && result.get(i + 2).kind == Kind.VERSE) {
                grouped.add(new Block(Kind.VERSE, first.text + "\n" + result.get(i + 2).text,
                        "", result.get(i + 1).text));
                i += 2;
            } else {
                grouped.add(first);
            }
        }
        return grouped;
    }
}
