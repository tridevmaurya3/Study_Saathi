package com.tridev.studysaathi;

import com.tridev.studysaathi.data.local.entity.DoubtHistoryEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Profile-scoped history filtering; empty selections mean All. */
final class DoubtHistoryFilters {
    private DoubtHistoryFilters() {}

    static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    static boolean matches(String actual, String selection) {
        return normalize(selection).isEmpty() || normalize(actual).equals(normalize(selection));
    }

    static List<String> subjects(List<DoubtHistoryEntity> history) {
        Map<String, String> unique = new TreeMap<>();
        for (DoubtHistoryEntity item : history) add(unique, item.getSubjectName());
        return new ArrayList<>(unique.values());
    }

    static List<String> chapters(List<DoubtHistoryEntity> history, String subject) {
        Map<String, String> unique = new TreeMap<>();
        for (DoubtHistoryEntity item : history) {
            if (matches(item.getSubjectName(), subject)) add(unique, item.getChapterTitle());
        }
        return new ArrayList<>(unique.values());
    }

    private static void add(Map<String, String> unique, String value) {
        String key = normalize(value);
        if (!key.isEmpty()) unique.putIfAbsent(key, value.trim());
    }

    static String availableSelection(List<String> options, String selection) {
        if (normalize(selection).isEmpty()) return "";
        for (String option : options) {
            if (normalize(option).equals(normalize(selection))) return option;
        }
        return "";
    }

    static List<DoubtHistoryEntity> filter(List<DoubtHistoryEntity> history, long profileId,
            String subject, String chapter, String search) {
        List<DoubtHistoryEntity> filtered = new ArrayList<>();
        String query = normalize(search);
        for (DoubtHistoryEntity item : history) {
            if (item.getProfileId() != profileId
                    || !matches(item.getSubjectName(), subject)
                    || !matches(item.getChapterTitle(), chapter)) continue;
            if (query.isEmpty()
                    || normalize(item.getQuestionText()).contains(query)
                    || normalize(item.getAnswerText()).contains(query)
                    || normalize(item.getSubjectName()).contains(query)
                    || normalize(item.getChapterTitle()).contains(query)) filtered.add(item);
        }
        return filtered;
    }
}
