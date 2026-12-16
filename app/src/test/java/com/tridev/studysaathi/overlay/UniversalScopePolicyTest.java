package com.tridev.studysaathi.overlay;

import org.junit.Test;
import static org.junit.Assert.*;

public class UniversalScopePolicyTest {
    @Test public void switchingStudentNeverReusesOtherStudentSession() {
        assertTrue(UniversalScopePolicy.sameSession(1, 10, 20, 1, 10, 20));
        assertFalse(UniversalScopePolicy.sameSession(2, 10, 20, 1, 10, 20));
        assertFalse(UniversalScopePolicy.sameSession(3, 0, 0, 2, 0, 0));
        assertFalse(UniversalScopePolicy.sameSession(0, 0, 0, 0, 0, 0));
    }
    @Test public void changingSubjectOrChapterStartsNewSession() {
        assertFalse(UniversalScopePolicy.sameSession(1, 11, 0, 1, 10, 20));
        assertFalse(UniversalScopePolicy.sameSession(1, 10, 21, 1, 10, 20));
        assertFalse(UniversalScopePolicy.sameSession(1, 10, 0, 1, 10, 20));
    }
    @Test public void sendingRequiresReadyExactScope() {
        assertFalse(UniversalScopePolicy.canSend(false,1,10,20,1,10,20));
        assertFalse(UniversalScopePolicy.canSend(true,2,10,20,1,10,20));
        assertFalse(UniversalScopePolicy.canSend(true,1,10,21,1,10,20));
        assertTrue(UniversalScopePolicy.canSend(true,2,0,0,2,0,0));
    }
    @Test public void obsoleteAsyncResponseCannotOverrideNewSelection() {
        assertFalse(UniversalScopePolicy.isCurrent(5,6));
        assertTrue(UniversalScopePolicy.isCurrent(6,6));
    }
    @Test public void compactRowsAdaptAtNarrowWidths() {
        assertTrue(UniversalScopePolicy.twoRows(285));
        assertTrue(UniversalScopePolicy.twoRows(309));
        assertFalse(UniversalScopePolicy.twoRows(310));
        assertFalse(UniversalScopePolicy.twoRows(360));
    }
}
