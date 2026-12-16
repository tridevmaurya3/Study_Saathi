package com.tridev.studysaathi.data.ai;

import org.junit.Test;
import static org.junit.Assert.*;

public class SharedAiHistoryPolicyTest {
    @Test public void allShowsOnlyTheActiveProfile() {
        assertTrue(SharedAiHistoryPolicy.matches(1,1,10,20,"हिंदी","बचपन",0,0,"",""));
        assertFalse(SharedAiHistoryPolicy.matches(1,2,10,20,"हिंदी","बचपन",0,0,"",""));
        assertFalse(SharedAiHistoryPolicy.matches(0,1,10,20,"हिंदी","बचपन",0,0,"",""));
    }
    @Test public void subjectAndChapterUseStableIds() {
        assertTrue(SharedAiHistoryPolicy.matches(1,1,10,20,"हिंदी","बचपन",10,0,"",""));
        assertFalse(SharedAiHistoryPolicy.matches(1,1,10,20,"हिंदी","बचपन",11,0,"",""));
        assertFalse(SharedAiHistoryPolicy.matches(1,1,10,20,"हिंदी","बचपन",10,21,"",""));
        assertTrue(SharedAiHistoryPolicy.matches(1,1,10,20,"हिंदी","बचपन",10,20,"",""));
    }
    @Test public void legacyNamedScopesStaySeparated() {
        assertTrue(SharedAiHistoryPolicy.matches(1,1,0,0,"हिंदी","बचपन",10,20,"हिंदी","बचपन"));
        assertFalse(SharedAiHistoryPolicy.matches(1,1,0,0,"हिंदी","बचपन",10,20,"हिंदी","वन्दना"));
    }
    @Test public void missingLegacyNamesCannotPassAnIdOnlyFilter() {
        assertFalse(SharedAiHistoryPolicy.matches(1,1,0,0,"","",10,0,"",""));
        assertFalse(SharedAiHistoryPolicy.matches(1,1,10,0,"हिंदी","",10,20,"हिंदी",""));
    }

    @Test public void mixedSubjectsAndDuplicateChapterTitlesRemainSeparate() {
        assertFalse(SharedAiHistoryPolicy.matches(1,1,11,20,"संस्कृत","वन्दना",10,20,"हिंदी","वन्दना"));
        assertFalse(SharedAiHistoryPolicy.matches(1,1,10,21,"हिंदी","वन्दना",10,20,"हिंदी","वन्दना"));
        assertTrue(SharedAiHistoryPolicy.matches(1,1,10,20,"Hindi renamed","Chapter renamed",10,20,"हिंदी","वन्दना"));
        assertFalse(SharedAiHistoryPolicy.matches(2,1,10,20,"हिंदी","वन्दना",10,20,"हिंदी","वन्दना"));
    }

    @Test public void dateGroupsUseLocalCalendarDays() {
        java.util.Calendar day = java.util.Calendar.getInstance();
        assertEquals("आज", SharedAiHistoryPolicy.dateGroup(day.getTimeInMillis()));
        day.add(java.util.Calendar.DAY_OF_YEAR, -1);
        assertEquals("कल", SharedAiHistoryPolicy.dateGroup(day.getTimeInMillis()));
        day.add(java.util.Calendar.DAY_OF_YEAR, -1);
        assertEquals("पुरानी चैट", SharedAiHistoryPolicy.dateGroup(day.getTimeInMillis()));
    }
}
