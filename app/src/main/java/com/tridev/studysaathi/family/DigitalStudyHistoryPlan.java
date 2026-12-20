package com.tridev.studysaathi.family;

/** Snapshot both cursors before either scan advances or resets its cursor. */
final class DigitalStudyHistoryPlan {
    static final int PAGE_LIMIT = 10;
    final boolean quiz, smart;

    DigitalStudyHistoryPlan(boolean retry, boolean quizAllowed, boolean smartAllowed,
                            long quizAfter, String smartAfter) {
        boolean quizPending = quizAllowed && quizAfter > 0;
        boolean smartPending = smartAllowed && !smartAfter.isEmpty();
        boolean resume = retry && (quizPending || smartPending);
        quiz = quizAllowed && (!resume || quizPending);
        smart = smartAllowed && (!resume || smartPending);
    }
}
