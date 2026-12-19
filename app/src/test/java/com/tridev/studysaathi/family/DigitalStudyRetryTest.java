package com.tridev.studysaathi.family;

import org.junit.Test;
import static org.junit.Assert.*;

public class DigitalStudyRetryTest {
    @Test public void boundedExponentialRetry() {
        assertEquals(10000L,DigitalStudyRetry.delayMillis(1));
        assertEquals(20000L,DigitalStudyRetry.delayMillis(2));
        assertEquals(40000L,DigitalStudyRetry.delayMillis(3));
        assertEquals(900000L,DigitalStudyRetry.delayMillis(8));
        assertEquals(900000L,DigitalStudyRetry.delayMillis(Integer.MAX_VALUE));
        assertEquals(8,DigitalStudyRetry.MAX_FAILURES);
    }
}
