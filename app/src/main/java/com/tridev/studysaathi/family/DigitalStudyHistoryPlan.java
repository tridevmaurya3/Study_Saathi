package com.tridev.studysaathi.family;

/** Snapshot both cursors before either scan advances or resets its cursor. */
final class DigitalStudyHistoryPlan {
    static final int PAGE_LIMIT = 10;
    final boolean quiz, smart;
    static final int QUIZ = 1, SMART = 2;

    int pending() {
        return (quiz ? QUIZ : 0) | (smart ? SMART : 0);
    }

    // A zero cursor can also mean the process died before the first checkpoint.
    // Only a matching work item can prove that one history already finished.
    static DigitalStudyHistoryPlan restore(boolean retry, boolean quizAllowed, boolean smartAllowed,
                                           long quizAfter, String smartAfter, int pending) {
        boolean known = retry && pending > 0 && pending <= (QUIZ | SMART);
        return new DigitalStudyHistoryPlan(known, quizAllowed, smartAllowed,
                quizAfter, smartAfter, known ? pending : 0);
    }

    DigitalStudyHistoryPlan(boolean retry, boolean quizAllowed, boolean smartAllowed,
                            long quizAfter, String smartAfter) {
        this(retry, quizAllowed, smartAllowed, quizAfter, smartAfter, 0);
    }

    private DigitalStudyHistoryPlan(boolean retry, boolean quizAllowed, boolean smartAllowed,
                                    long quizAfter, String smartAfter, int pending) {
        boolean quizPending = quizAllowed && (quizAfter > 0 || (pending & QUIZ) != 0);
        boolean smartPending = smartAllowed && (!smartAfter.isEmpty() || (pending & SMART) != 0);
        boolean resume = retry && (quizPending || smartPending);
        quiz = quizAllowed && (!resume || quizPending);
        smart = smartAllowed && (!resume || smartPending);
    }
}
