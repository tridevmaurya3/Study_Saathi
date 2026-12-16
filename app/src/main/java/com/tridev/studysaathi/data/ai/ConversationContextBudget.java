package com.tridev.studysaathi.data.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.Arrays;
import java.util.Locale;
import java.text.Normalizer;
import java.util.regex.Pattern;

/** Device-local rolling history; only recent complete, bounded excerpts are sent to the tutor. */
public final class ConversationContextBudget {
    public static final int MAX_STORED_TURNS = 24;
    public static final int MAX_SENT_TURNS = 8;
    public static final int FLOATING_CHARACTERS = 3600;
    public static final int STANDARD_CHARACTERS = 8000;
    private static final String SEPARATOR = "\n\n-----\n\n";

    private ConversationContextBudget() { }

    public static String append(String history, String question, String answer) {
        if (question == null || answer == null || question.trim().isEmpty()
                || answer.trim().isEmpty()) return history == null ? "" : history;
        List<String> turns = split(history);
        turns.add("Student: " + excerpt(question, 650) + "\nTutor: " + excerpt(answer, 1100));
        return String.join(SEPARATOR, turns.subList(Math.max(0, turns.size() - MAX_STORED_TURNS),
                turns.size()));
    }

    public static String forRequest(String history, int budget) {
        return forRequest(history, budget, "");
    }

    public static String forRequest(String history, int budget, String currentQuestion) {
        List<String> turns = split(history);
        if (turns.isEmpty()) return "";
        int latest = turns.size() - 1;
        if (turns.get(latest).length() > budget) return "";
        // Always include the latest turn. Reserve room for one strongly matching older turn.
        Set<Integer> selected = new HashSet<>();
        selected.add(latest);
        int used = turns.get(latest).length();
        int older = relevantOlderTurn(turns, currentQuestion);
        if (older >= 0 && used + SEPARATOR.length() + turns.get(older).length() <= budget) {
            selected.add(older);
            used += SEPARATOR.length() + turns.get(older).length();
        }
        for (int i = latest - 1; i >= 0 && selected.size() < MAX_SENT_TURNS; i--) {
            if (selected.contains(i)) continue;
            int cost = SEPARATOR.length() + turns.get(i).length();
            if (used + cost > budget) break;
            selected.add(i);
            used += cost;
        }
        List<String> result = new ArrayList<>();
        for (int i = 0; i < turns.size(); i++) if (selected.contains(i)) result.add(turns.get(i));
        return String.join(SEPARATOR, result);
    }

    private static int relevantOlderTurn(List<String> turns, String question) {
        Set<String> query = terms(question);
        if (query.size() < 2) return -1;
        int best = -1;
        int bestScore = 1; // require two matching meaningful terms
        for (int i = turns.size() - 3; i >= 0; i--) {
            String turn = turns.get(i);
            int end = turn.indexOf("\nTutor: ");
            Set<String> words = terms(turn.substring(9, end));
            words.retainAll(query);
            if (words.size() > bestScore) {
                best = i;
                bestScore = words.size();
            }
        }
        return best;
    }

    private static Set<String> terms(String value) {
        String normalized = Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT);
        Set<String> result = new HashSet<>(Arrays.asList(normalized.split("[^\\p{L}\\p{M}\\p{N}]+")));
        result.removeIf(word -> word.length() < 3 || word.matches("\\p{N}+"));
        result.removeAll(Arrays.asList("बताओ", "समझाओ", "प्रश्न", "सवाल", "उदाहरण", "इसके", "उसके",
                "इसका", "पहले", "पुराना", "what", "explain", "the", "please", "question", "answer"));
        return result;
    }

    public static String lastQuestion(String history) {
        List<String> turns = split(history);
        if (turns.isEmpty()) return "";
        String last = turns.get(turns.size() - 1);
        int end = last.indexOf("\nTutor: ");
        return last.startsWith("Student: ") && end >= 9 ? last.substring(9, end) : "";
    }

    private static List<String> split(String history) {
        List<String> turns = new ArrayList<>();
        if (history != null && !history.isEmpty()) {
            for (String turn : history.split(Pattern.quote(SEPARATOR))) {
                if (turn.startsWith("Student: ") && turn.contains("\nTutor: ")) turns.add(turn);
            }
        }
        return turns;
    }

    private static String excerpt(String text, int max) {
        String clean = text.replace(SEPARATOR, "\n\n").replace("\nTutor: ", "\nTutor — ").trim();
        if (clean.length() <= max) return clean;
        // Preserve both the opening context and any conclusion rather than splitting a UTF-16 pair.
        int head = max * 2 / 3;
        int tail = clean.length() - (max - head - 5);
        if (Character.isHighSurrogate(clean.charAt(head - 1))) head--;
        if (Character.isLowSurrogate(clean.charAt(tail))) tail++;
        return clean.substring(0, head) + " […] " + clean.substring(tail);
    }
}
