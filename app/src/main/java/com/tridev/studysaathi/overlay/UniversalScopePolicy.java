package com.tridev.studysaathi.overlay;

/** Pure guard shared by scope loading and the Universal chat service. */
final class UniversalScopePolicy {
    private UniversalScopePolicy() {}

    static boolean sameSession(long profile, long subject, long chapter,
                               long owner, long chatSubject, long chatChapter) {
        return profile > 0 && profile == owner && subject == chatSubject && chapter == chatChapter;
    }

    static boolean canSend(boolean ready, long selectedProfile, long selectedSubject, long selectedChapter,
                           long owner, long chatSubject, long chatChapter) {
        return ready && sameSession(selectedProfile, selectedSubject, selectedChapter,
                owner, chatSubject, chatChapter);
    }

    static boolean isCurrent(int request, int generation) { return request == generation; }
    static boolean twoRows(int availableDp) { return availableDp < 310; }
}
