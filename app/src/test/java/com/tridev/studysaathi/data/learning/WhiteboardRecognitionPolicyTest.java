package com.tridev.studysaathi.data.learning;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class WhiteboardRecognitionPolicyTest {
    @Test public void verifiedOnlyWithAgreementAndThreshold() {
        assertTrue(WhiteboardRecognitionPolicy.decide(Arrays.asList("1+1","1+7"),"1 + 1",.98f).verified);
        assertTrue(WhiteboardRecognitionPolicy.decide(Collections.singletonList("१+२"),"1+2",.95f).verified);
        assertFalse(WhiteboardRecognitionPolicy.decide(Collections.singletonList("1+1"),"1+1",.949f).verified);
        assertFalse(WhiteboardRecognitionPolicy.decide(Collections.singletonList("1+1"),"1+7",.99f).verified);
    }
    @Test public void unavailableConfidenceRequiresReview() {
        assertFalse(WhiteboardRecognitionPolicy.decide(Collections.singletonList("A+B"),"A+B",-1).verified);
        assertFalse(WhiteboardRecognitionPolicy.decide(Collections.emptyList(),"A+B",.99f).verified);
        assertFalse(WhiteboardRecognitionPolicy.decide(Collections.singletonList("A+B"),"AfB",.98f).verified);
        assertFalse(WhiteboardRecognitionPolicy.decide(Collections.singletonList("1 2"),"12",.99f).verified);
        assertFalse(WhiteboardRecognitionPolicy.decide(Collections.singletonList("A"),"A",Float.NaN).verified);
    }
    @Test public void preservesOriginalCandidates() {
        WhiteboardRecognitionPolicy.Decision d=WhiteboardRecognitionPolicy.decide(Arrays.asList("2+3","2+8"),"2+8",.99f);
        assertEquals("2+3",d.text); assertEquals(Arrays.asList("2+3","2+8"),d.candidates);
        assertFalse(d.verified);
    }
}
