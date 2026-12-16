package com.tridev.studysaathi.data.ai;

/** Length-prefixed local key: no ambiguous delimiters and no cross-profile fallback. */
public final class ConversationScopeKey {
    private ConversationScopeKey() { }

    public static String of(long profileId, long subjectId, String subject,
                            long chapterId, String chapter) {
        return "scope_v2_" + profileId + ":" + subjectId + ":" + chapterId + ":"
                + part(subject) + part(chapter);
    }

    private static String part(String value) {
        String text = value == null ? "" : value.trim();
        return text.length() + ":" + text;
    }
}
