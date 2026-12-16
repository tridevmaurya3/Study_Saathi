package com.tridev.studysaathi.data.ai;

/** Profile and scope isolation, independent of Android storage. */
public final class SharedAiHistoryPolicy {
    private SharedAiHistoryPolicy() {}
    public static boolean matches(long owner, long profile, long subjectId, long chapterId,
                                  String subjectName, String chapterName,
                                  long filterSubject, long filterChapter, String filterName, String filterChapterName) {
        if (owner <= 0 || owner != profile) return false;
        return scopeMatches(subjectId, subjectName, filterSubject, filterName)
                && scopeMatches(chapterId, chapterName, filterChapter, filterChapterName);
    }

    private static boolean scopeMatches(long id, String name, long filterId, String filterName) {
        if (filterId > 0) {
            if (id > 0) return id == filterId;
            // Legacy records lacking an ID need a known, matching name; unknown records
            // cannot be treated as belonging to a specifically selected subject/chapter.
            return !blank(filterName) && same(name, filterName);
        }
        return blank(filterName) || same(name, filterName);
    }
    private static boolean blank(String s) { return s == null || s.trim().isEmpty(); }
    private static boolean same(String a, String b) { return a != null && b != null && a.trim().equalsIgnoreCase(b.trim()); }

    public static String dateGroup(long date) {
        java.util.Calendar today = java.util.Calendar.getInstance();
        java.util.Calendar value = java.util.Calendar.getInstance();
        value.setTimeInMillis(date);
        if (today.get(java.util.Calendar.YEAR) == value.get(java.util.Calendar.YEAR)
                && today.get(java.util.Calendar.DAY_OF_YEAR) == value.get(java.util.Calendar.DAY_OF_YEAR)) return "आज";
        today.add(java.util.Calendar.DAY_OF_YEAR, -1);
        if (today.get(java.util.Calendar.YEAR) == value.get(java.util.Calendar.YEAR)
                && today.get(java.util.Calendar.DAY_OF_YEAR) == value.get(java.util.Calendar.DAY_OF_YEAR)) return "कल";
        return "पुरानी चैट";
    }
}
