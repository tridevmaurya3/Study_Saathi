package com.tridev.studysaathi.family;

import androidx.work.WorkInfo;
import org.junit.Test;
import static org.junit.Assert.*;

public class DigitalStudyChangeSyncTest {
    @Test public void waitingWorkCoalescesAdditionalInvalidations() {
        assertTrue(DigitalStudyChangeSync.waiting(WorkInfo.State.ENQUEUED));
        assertTrue(DigitalStudyChangeSync.waiting(WorkInfo.State.BLOCKED));
    }

    @Test public void runningAndTerminalWorkPermitNewWakeup() {
        assertFalse(DigitalStudyChangeSync.waiting(WorkInfo.State.RUNNING));
        assertFalse(DigitalStudyChangeSync.waiting(WorkInfo.State.SUCCEEDED));
        assertFalse(DigitalStudyChangeSync.waiting(WorkInfo.State.FAILED));
        assertFalse(DigitalStudyChangeSync.waiting(WorkInfo.State.CANCELLED));
    }
    @Test public void cachedScopeIsLimitedToExplicitProfileAndProgressFlags() {
        assertTrue(DigitalStudyChangeSync.verifiedScopes(false,false).isEmpty());
        assertEquals(java.util.Collections.singletonList("profile"),DigitalStudyChangeSync.verifiedScopes(true,false));
        assertEquals(java.util.Collections.singletonList("progress"),DigitalStudyChangeSync.verifiedScopes(false,true));
        assertEquals(java.util.Arrays.asList("profile","progress"),DigitalStudyChangeSync.verifiedScopes(true,true));
    }
}
