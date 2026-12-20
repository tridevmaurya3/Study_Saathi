package com.tridev.studysaathi.family;

import org.junit.Test;
import static org.junit.Assert.*;

public class DigitalStudyHistoryPlanTest {
    @Test public void resumesOnlyUnfinishedHistories(){
        DigitalStudyHistoryPlan plan=new DigitalStudyHistoryPlan(true,true,true,1000,"");
        assertTrue(plan.quiz);
        assertFalse(plan.smart);
        plan=new DigitalStudyHistoryPlan(true,true,true,0,"attempt");
        assertFalse(plan.quiz);
        assertTrue(plan.smart);
    }
    @Test public void freshWorkChecksForUpdatesAndResumes(){
        DigitalStudyHistoryPlan plan=new DigitalStudyHistoryPlan(false,true,true,0,"attempt");
        assertTrue(plan.quiz);
        assertTrue(plan.smart);
    }
    @Test public void staleCursorCannotRestoreConsent(){
        DigitalStudyHistoryPlan plan=new DigitalStudyHistoryPlan(true,true,false,0,"attempt");
        assertTrue(plan.quiz);
        assertFalse(plan.smart);
    }
    @Test public void retryBeforeFirstCheckpointCanStartBoth(){
        DigitalStudyHistoryPlan plan=new DigitalStudyHistoryPlan(true,true,true,0,"");
        assertTrue(plan.quiz);
        assertTrue(plan.smart);
    }
}
