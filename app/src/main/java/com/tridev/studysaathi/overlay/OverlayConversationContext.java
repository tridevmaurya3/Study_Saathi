package com.tridev.studysaathi.overlay;

/** Keeps the newest successful turns within the request budget. */
final class OverlayConversationContext {
    private static final String TURN_SEPARATOR = "\n\n-----\n\n";
    private static final int MAX_LENGTH = 3600;
    private static final int MAX_TURNS = 4;

    private OverlayConversationContext() { }

    static String append(String previous, String question, String answer) {
        String latest = "Student: " + limit(question, 650) + "\nTutor: " + limit(answer, 1800);
        if (previous.isEmpty()) return latest;

        String[] turns = previous.split(java.util.regex.Pattern.quote(TURN_SEPARATOR));
        String context = latest;
        for (int index = turns.length - 1; index >= 0 && turns.length - index < MAX_TURNS; index--) {
            if (turns[index].length() + TURN_SEPARATOR.length() + context.length() > MAX_LENGTH) break;
            context = turns[index] + TURN_SEPARATOR + context;
        }
        return context;
    }

    static String lastQuestion(String context) {
        if (context.isEmpty()) return "";
        int separator = context.lastIndexOf(TURN_SEPARATOR);
        String latest = separator < 0 ? context : context.substring(separator + TURN_SEPARATOR.length());
        int answer = latest.indexOf("\nTutor: ");
        return answer < 0 ? "" : latest.substring("Student: ".length(), answer);
    }

    private static String limit(String text, int maximum) {
        String clean = text.replace(TURN_SEPARATOR, "\n\n").trim();
        int end = Math.min(clean.length(), maximum);
        if (end > 0 && Character.isHighSurrogate(clean.charAt(end - 1))) end--;
        return clean.substring(0, end);
    }
}
