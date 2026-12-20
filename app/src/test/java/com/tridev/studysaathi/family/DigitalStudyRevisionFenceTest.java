package com.tridev.studysaathi.family;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.tridev.studysaathi.family.DigitalStudyRevisionFence.Decision.*;
public class DigitalStudyRevisionFenceTest {
    @Test public void newRecordAndFirstCommitRecovery(){
        assertEquals(WRITE_NEXT,DigitalStudyRevisionFence.decide(0,0,null,false,false));
        assertEquals(ACKNOWLEDGE,DigitalStudyRevisionFence.decide(0,1,false,false,true));
        assertEquals(CONFLICT,DigitalStudyRevisionFence.decide(0,2,false,false,true));
    }
    @Test public void exactRetryOnly(){
        assertEquals(ACKNOWLEDGE,DigitalStudyRevisionFence.decide(5,5,false,false,true));
        assertEquals(ACKNOWLEDGE,DigitalStudyRevisionFence.decide(5,6,false,false,true));
        assertEquals(CONFLICT,DigitalStudyRevisionFence.decide(5,7,false,false,true));
        assertEquals(CONFLICT,DigitalStudyRevisionFence.decide(5,4,false,false,true));
    }
    @Test public void changedRecordCannotAdoptRevision(){
        assertEquals(WRITE_NEXT,DigitalStudyRevisionFence.decide(5,5,false,false,false));
        assertEquals(CONFLICT,DigitalStudyRevisionFence.decide(5,6,false,false,false));
        assertEquals(CONFLICT,DigitalStudyRevisionFence.decide(5,0,null,false,false));
    }
    @Test public void tombstonesNeedKnownRevision(){
        assertEquals(CONFLICT,DigitalStudyRevisionFence.decide(5,5,true,false,false));
        assertEquals(CONFLICT,DigitalStudyRevisionFence.decide(0,0,null,true,false));
        assertEquals(WRITE_NEXT,DigitalStudyRevisionFence.decide(5,5,false,true,false));
        assertEquals(ACKNOWLEDGE,DigitalStudyRevisionFence.decide(5,6,true,true,true));
        assertEquals(CONFLICT,DigitalStudyRevisionFence.decide(5,7,true,true,true));
    }
    @Test public void malformedAndOverflowFailClosed(){
        assertEquals(CONFLICT,DigitalStudyRevisionFence.decide(1,1,null,false,true));
        assertEquals(CONFLICT,DigitalStudyRevisionFence.decide(-1,1,false,false,true));
        assertEquals(CONFLICT,DigitalStudyRevisionFence.decide(Long.MAX_VALUE,Long.MAX_VALUE,false,false,true));
    }
}
