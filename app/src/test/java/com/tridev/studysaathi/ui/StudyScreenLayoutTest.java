package com.tridev.studysaathi.ui;

import org.junit.Test;

import static org.junit.Assert.*;

public class StudyScreenLayoutTest {
    @Test public void narrowScreensAndLargeFontsStackProfileFields() {
        assertTrue(StudyScreenLayout.stackProfileFields(320, 1f));
        assertTrue(StudyScreenLayout.stackProfileFields(411, 1.35f));
        assertFalse(StudyScreenLayout.stackProfileFields(390, 1f));
    }

    @Test public void keyboardInsetIsOnlyAppliedOnceAndBoundsTheFloatingCard() {
        int available = StudyScreenLayout.availableCompanionHeight(600,
                StudyScreenLayout.remainingImeInset(280, 24), 18);
        assertEquals(326, available);
        assertEquals(0, StudyScreenLayout.remainingImeInset(280, 280));
        assertEquals(582, StudyScreenLayout.availableCompanionHeight(600, 0, 18));
        assertEquals(1, StudyScreenLayout.availableCompanionHeight(200, 280, 18));
    }
}
