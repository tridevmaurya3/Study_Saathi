package com.tridev.studysaathi.data.learning;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shared flashcard instructions and a conservative fallback for legacy AI labels. */
public final class SmartFlashcardLabels {
    public static final String PROMPT = "When making flashcards (including follow-ups), use two short semantic "
            + "labels with a colon on separate lines, one fact or concept per card. Choose labels by actual "
            + "content and subject, in the requested answer language: Sanskrit verse श्लोक / भावार्थ, "
            + "Sanskrit prose मूल पाठ / भावार्थ, Hindi मूल पाठ / व्याख्या, vocabulary शब्द / अर्थ "
            + "(English Word / Meaning), maths सूत्र / हल, science अवधारणा / स्पष्टीकरण, "
            + "history घटना / विवरण, recall questions प्रश्न / उत्तर. Translate labels for English answers. "
            + "If unclear use मुख्य बिंदु / व्याख्या (Key point / Explanation). "
            + "Never label flashcard fields Front, Back, फ्रंट or बैक.";

    // Match only field labels at line starts (optionally bulleted/numbered) or after a pipe.
    // Fenced code is skipped; inline prose and ordinary uses of these words are preserved.
    private static final Pattern FIELD = Pattern.compile(
            "(?ms)^\\h*(?:```|~~~).*?^\\h*(?:```|~~~)[^\\r\\n]*|"
                    + "(?im)(?:^\\h*(?:(?:[-*+•]|\\d+[.)])\\h+)?|\\|\\h*)"
                    + "(?:\\*{1,2}|_{1,2})?(front|back|फ्रंट|फ्रन्ट|बैक)"
                    + "(?:\\*{1,2}|_{1,2})?\\h*[:：]");

    private SmartFlashcardLabels() {}

    public static boolean isFlashcardRequest(String value) {
        String text = lower(value);
        return has(text, "flashcard", "flash card", "फ्लैशकार्ड", "फ्लैश कार्ड",
                "फ़्लैशकार्ड", "फ़्लैश कार्ड", "cards बनाओ", "कार्ड बनाओ");
    }

    /**
     * Keep AI-selected semantic labels untouched. Convert only paired legacy fields in
     * flashcard context, preserving all card content, punctuation and formatting.
     */
    public static String normalize(String answer, String question, String subject,
                                   String language, String conversation) {
        if (answer == null || !(isFlashcardRequest(question) || isFlashcardRequest(answer)
                || isFlashcardRequest(conversation))) return answer;
        String[] pair = fallback(question, subject, language);
        Matcher fields = FIELD.matcher(answer);
        StringBuilder result = new StringBuilder();
        int copied = 0;
        int frontStart = -1;
        int frontEnd = -1;
        while (fields.find()) {
            String label = fields.group(1);
            if (label == null) {
                frontStart = -1;
                continue;
            }
            if (has(lower(label), "front", "फ्रंट", "फ्रन्ट")) {
                frontStart = fields.start(1);
                frontEnd = fields.end(1);
            } else if (frontStart >= 0) {
                result.append(answer, copied, frontStart).append(pair[0])
                        .append(answer, frontEnd, fields.start(1)).append(pair[1]);
                copied = fields.end(1);
                frontStart = -1;
            }
        }
        return copied == 0 ? answer : result.append(answer, copied, answer.length()).toString();
    }

    private static String[] fallback(String question, String subject, String language) {
        String q = lower(question);
        String s = lower(subject);
        String l = lower(language);
        boolean english = has(q, "in english", "english only", "अंग्रेजी में", "अंग्रेज़ी में")
                || (!has(q, "in hindi", "in hinglish", "हिंदी में", "हिन्दी में", "हिंग्लिश")
                && (l.equals("en") || (l.contains("english") && !has(l, "hindi", "hinglish"))));
        if (has(q, "question and answer", "question-answer", "प्रश्न उत्तर", "प्रश्न-उत्तर", "quiz")) {
            return labels(english, "प्रश्न", "उत्तर", "Question", "Answer");
        }
        if (has(q, "vocabulary", "word meaning", "शब्दार्थ", "शब्दावली", "शब्दों के अर्थ")
                || has(s, "english", "अंग्रेजी", "अंग्रेज़ी")) {
            return labels(english || has(s, "english", "अंग्रेजी", "अंग्रेज़ी"),
                    "शब्द", "अर्थ", "Word", "Meaning");
        }
        if (has(s, "sanskrit", "संस्कृत") || has(q, "sanskrit", "संस्कृत")) {
            return has(q, "verse", "shlok", "श्लोक")
                    ? labels(english, "श्लोक", "भावार्थ", "Verse", "Meaning")
                    : labels(english, "मूल पाठ", "भावार्थ", "Original text", "Meaning");
        }
        if (has(s, "hindi", "हिंदी", "हिन्दी")) {
            return labels(english, "मूल पाठ", "व्याख्या", "Original text", "Explanation");
        }
        if (has(s, "math", "गणित") && has(q, "formula", "सूत्र", "solve", "हल")) {
            return labels(english, "सूत्र", "हल", "Formula", "Solution");
        }
        if (has(s, "science", "biology", "physics", "chemistry", "विज्ञान")) {
            return labels(english, "अवधारणा", "स्पष्टीकरण", "Concept", "Explanation");
        }
        if (has(s, "history", "इतिहास")) {
            return labels(english, "घटना", "विवरण", "Event", "Details");
        }
        if (has(s, "general knowledge", "सामान्य ज्ञान", "g.k.") || s.equals("gk")) {
            return labels(english, "प्रश्न", "उत्तर", "Question", "Answer");
        }
        return labels(english, "मुख्य बिंदु", "व्याख्या", "Key point", "Explanation");
    }

    private static String[] labels(boolean english, String first, String second,
                                   String englishFirst, String englishSecond) {
        return english ? new String[]{englishFirst, englishSecond} : new String[]{first, second};
    }

    private static String lower(String text) {
        return text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean has(String text, String... terms) {
        for (String term : terms) if (text.contains(term)) return true;
        return false;
    }
}
