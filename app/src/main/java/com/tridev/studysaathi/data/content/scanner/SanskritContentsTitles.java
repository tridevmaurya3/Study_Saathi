package com.tridev.studysaathi.data.content.scanner;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Keeps the Devanagari title and its parenthesized English gloss from their respective passes. */
final class SanskritContentsTitles {
    private static final Pattern DEVANAGARI = Pattern.compile("[\\p{IsDevanagari}&&\\p{L}]");
    private static final Pattern LATIN = Pattern.compile("[\\p{IsLatin}&&\\p{L}]");
    private static final Pattern PARENTHESIZED = Pattern.compile("\\(([^()]*)[)\\]}]");
    private static final Pattern ORDINAL = Pattern.compile(
            "^\\s*(?:\\p{Nd}{1,3}[.,·•।)]?|[IVXLCDM]{1,6}[.)]?)\\s*",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern DIGIT = Pattern.compile("\\p{Nd}");
    private static final Pattern LATIN_SUFFIX = Pattern.compile("\\b[\\p{IsLatin}]{2,}(?:\\s+[\\p{IsLatin}]{2,})+");
    private static final Pattern PAGE = Pattern.compile("(?:\\s+|(?<=\\)))\\p{Nd}{1,4}\\s*$");

    private SanskritContentsTitles() {}

    static boolean isSanskrit(String label) {
        String normalized = label.toLowerCase(Locale.ROOT).trim();
        return normalized.equals("sa") || normalized.equals("san")
                || normalized.contains("sanskrit") || normalized.contains("संस्कृत");
    }

    static List<OcrReadingOrder.Span> refine(List<OcrReadingOrder.Span> original,
            List<OcrReadingOrder.Span> latin, List<OcrReadingOrder.Span> contrastDevanagari,
            List<OcrReadingOrder.Span> contrastLatin) {
        List<OcrReadingOrder.Span> translations = new ArrayList<>(latin);
        translations.addAll(contrastLatin);
        List<OcrReadingOrder.Span> result = new ArrayList<>(original.size());
        for (OcrReadingOrder.Span row : original) {
            if (!DEVANAGARI.matcher(row.text).find()) {
                result.add(row);
                continue;
            }
            String existing = nativePart(row.text);
            OcrReadingOrder.Span alternate = matchingNativeRow(row, contrastDevanagari, existing);
            String nativeTitle = alternate == null ? existing : nativePart(alternate.text);
            String translation = findTranslation(row, translations);
            if (nativeTitle.equals(existing) && translation == null) {
                result.add(row);
                continue;
            }
            String prefix = ordinal(row.text);
            Matcher page = PAGE.matcher(row.text);
            boolean hasPage = page.find();
            String suffix = hasPage ? " " + page.group().trim() : "";
            int nativeEnd = glossStart(row.text);
            String oldGloss = nativeEnd < 0 ? "" : row.text.substring(nativeEnd,
                    hasPage ? page.start() : row.text.length()).trim();
            if (translation == null) translation = oldGloss;
            String updated = (prefix + " " + nativeTitle
                    + (translation.isEmpty() ? "" : " " + translation) + suffix).trim();
            result.add(new OcrReadingOrder.Span(updated,
                    row.left, row.top, row.right, row.bottom, row.slope));
        }
        return result;
    }

    private static OcrReadingOrder.Span matchingNativeRow(OcrReadingOrder.Span row,
            List<OcrReadingOrder.Span> candidates, String existing) {
        OcrReadingOrder.Span best = null;
        int bestScore = scriptScore(existing);
        int minimumLetters = Math.max(2, count(DEVANAGARI, existing) * 3 / 4);
        for (OcrReadingOrder.Span candidate : candidates) {
            if (!sameLine(row, candidate)) continue;
            String title = nativePart(candidate.text);
            if (count(DEVANAGARI, title) < minimumLetters) continue;
            int score = scriptScore(title);
            int originalLetters = (int) existing.codePoints().filter(Character::isLetter).count();
            if (count(DEVANAGARI, existing) == originalLetters
                    && count(DEVANAGARI, title) <= originalLetters + 2) continue;
            if (score > bestScore + 2) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    private static int scriptScore(String text) {
        int nativeLetters = count(DEVANAGARI, text);
        int letters = (int) text.codePoints().filter(Character::isLetter).count();
        return nativeLetters - 4 * (letters - nativeLetters);
    }

    private static String findTranslation(OcrReadingOrder.Span row, List<OcrReadingOrder.Span> candidates) {
        String best = null;
        int bestScore = 0;
        for (OcrReadingOrder.Span candidate : candidates) {
            if (!sameLine(row, candidate)) continue;
            Matcher matcher = PARENTHESIZED.matcher(candidate.text);
            while (matcher.find()) {
                String text = matcher.group(1).trim();
                int letters = (int) text.codePoints().filter(Character::isLetter).count();
                int latin = count(LATIN, text);
                if (latin < 4 || latin != letters
                        || !text.matches("[\\p{IsLatin}\\p{Nd}\\s:;,.!?&'’–—/\\-]+")) continue;
                int score = latin - 3 * count(DIGIT, text);
                for (String word : text.split("\\W+")) {
                    if (word.length() > 3 && (!word.matches(".*[aeiouyAEIOUY].*")
                            || word.substring(1).matches(".*[A-Z].*"))) score -= 4;
                }
                if (score > bestScore) {
                    bestScore = score;
                    best = "(" + text + ")";
                }
            }
        }
        return best;
    }

    private static boolean sameLine(OcrReadingOrder.Span first, OcrReadingOrder.Span second) {
        int overlap = Math.min(first.right, second.right) - Math.max(first.left, second.left);
        double expectedY = first.centerY() + first.slope * (second.centerX() - first.centerX());
        return overlap >= Math.min(first.width(), second.width()) * .55
                && Math.abs(expectedY - second.centerY()) <= Math.max(5, first.height() * .45);
    }

    private static String nativePart(String row) {
        String title = ORDINAL.matcher(row).replaceFirst("");
        int start = glossStart(title);
        if (start >= 0) title = title.substring(0, start);
        return PAGE.matcher(title).replaceFirst("").trim();
    }

    private static int glossStart(String text) {
        for (int i = text.length() - 1; i >= 0; i--) {
            char punctuation = text.charAt(i);
            if (punctuation != '(' && punctuation != '[' && punctuation != '{') continue;
            String tail = text.substring(i + 1);
            int latin = count(LATIN, tail);
            if (latin >= 4 && latin > count(DEVANAGARI, tail)) return i;
        }
        Matcher suffix = LATIN_SUFFIX.matcher(text);
        while (suffix.find()) {
            String tail = text.substring(suffix.start());
            if (DEVANAGARI.matcher(text.substring(0, suffix.start())).find()
                    && count(LATIN, tail) >= 4 && count(DEVANAGARI, tail) <= 1) {
                return suffix.start();
            }
        }
        return -1;
    }

    private static String ordinal(String row) {
        Matcher matcher = ORDINAL.matcher(row);
        return matcher.find() ? matcher.group().trim() : "";
    }

    private static int count(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        int count = 0;
        while (matcher.find()) count++;
        return count;
    }
}
