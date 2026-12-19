package com.tridev.studysaathi.family;

/** Bounded network retry schedule; permanent errors and conflicts are never auto-overwritten. */
final class DigitalStudyRetry {
    static final int MAX_FAILURES=8;
    static long delayMillis(int failureCount) {
        int shift=Math.max(0,Math.min(failureCount,8)-1);
        return Math.min(900000L,10000L*(1L<<shift));
    }
}
