package com.tridev.studysaathi.data.exam;
import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import static org.junit.Assert.*;
public class SmartExamResultStoreTest {
    @Test public void onlySubmittedBoundResultAndProvisionalWrittenCount() {
        ExamRules.Question mcq=new ExamRules.Question("Q1","mcq",Arrays.asList("a","b"),"a","",2,1,"");
        ExamRules.Question written=new ExamRules.Question("Q2","written",Collections.emptyList(),"correct","",8,1,"");
        ExamRules.Session s=new ExamRules.Session(Arrays.asList(mcq,written),"Science","Food",60,1000);
        s.resultId="attempt";s.resultProfileId=5;s.resultProfileCreatedAt=10;
        assertTrue(SmartExamResultStore.summary(s).isEmpty());
        s.answer(0,"a",2000);s.answer(1,"different",2000);s.submit(3000);s.resultSubmittedWallTime=10000;
        Map<String,Object> result=SmartExamResultStore.summary(s);
        assertEquals(1,result.get("pending_review"));
        assertEquals(2,result.get("earned_marks"));assertEquals(20,result.get("score_percent"));
        assertFalse(result.containsKey("answers"));
        s.resultProfileId=0;assertTrue(SmartExamResultStore.summary(s).isEmpty());
    }
}
