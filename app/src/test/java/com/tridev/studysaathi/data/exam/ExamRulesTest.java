package com.tridev.studysaathi.data.exam;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class ExamRulesTest {
 @Test public void examIntentMultilingual(){assertTrue(ExamRules.isExamRequest("मेरे current subject और chapter का timed mock test लो"));assertTrue(ExamRules.isExamRequest("मॉक टेस्ट लो"));assertFalse(ExamRules.isExamRequest("What is a mock test?"));assertFalse(ExamRules.isExamRequest("Explain photosynthesis"));}
 @Test public void marksTotal(){int sum=0;for(int i=0;i<7;i++)sum+=ExamRules.marksAt(i,7,20);assertEquals(20,sum);}
 private ExamRules.Session session(){return new ExamRules.Session(Arrays.asList(new ExamRules.Question("Question","mcq",Arrays.asList("A","B"),"A","Explanation",2,1,"source"),new ExamRules.Question("Written","written",Collections.emptyList(),"model answer","Explanation",3,2,"source")),"Science","Chapter",60,1000);}
 @Test public void deadlineNeverResets(){ExamRules.Session s=session();assertEquals(60L,s.remaining(1000));assertEquals(15L,s.remaining(46000));assertEquals(0L,s.remaining(61000));assertFalse(s.answer(0,"A",61000));}
 @Test public void submittedLocksAnswers(){ExamRules.Session s=session();assertTrue(s.answer(0,"A",1001));s.submit(2000);assertFalse(s.answer(0,"B",2001));assertEquals(2,s.earned());assertEquals(1,s.skipped());}
 @Test public void writtenNeedsManualReview(){ExamRules.Session s=session();s.answer(1,"alternative answer",1002);s.submit(2000);assertTrue(s.pending(1));assertEquals(1,s.pendingCount());}
}
