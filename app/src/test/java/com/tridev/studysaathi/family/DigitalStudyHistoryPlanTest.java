package com.tridev.studysaathi.family;

import org.junit.Test;
import static org.junit.Assert.*;

public class DigitalStudyHistoryPlanTest {
    @Test public void zeroCursorBeforeFirstCheckpointIsStillPending(){
        assertEquals(3,DigitalStudyHistoryPlan.restore(true,true,true,0,"attempt",3).pending());
        assertEquals(3,DigitalStudyHistoryPlan.restore(true,true,true,100,"",3).pending());
    }
    @Test public void finishedHistoryDoesNotReopenWhenOtherCheckpointFails(){
        assertEquals(1,DigitalStudyHistoryPlan.restore(true,true,true,0,"",1).pending());
        assertEquals(2,DigitalStudyHistoryPlan.restore(true,true,true,0,"",2).pending());
    }
    @Test public void unknownJournalRescansWithinCurrentConsentOnly(){
        for(int mask:new int[]{0,-1,4,99}){
            assertEquals(3,DigitalStudyHistoryPlan.restore(true,true,true,0,"attempt",mask).pending());
            assertEquals(1,DigitalStudyHistoryPlan.restore(true,true,false,0,"attempt",mask).pending());
        }
        assertEquals(0,DigitalStudyHistoryPlan.restore(true,false,false,12,"attempt",3).pending());
        assertEquals(3,DigitalStudyHistoryPlan.restore(false,true,true,0,"",1).pending());
    }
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
