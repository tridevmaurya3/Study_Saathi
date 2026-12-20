package com.tridev.studysaathi.family;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class DigitalStudySmartExamFenceTest {
    private final Map<String,Object> source=Map.of("attempt_id","id","subject_name","संस्कृत","earned_marks",4L,"total_marks",5L);
    @Test public void exactSnapshot(){assertTrue(DigitalStudySmartExamFence.same(source,source));}
    @Test public void integerAndLongEquivalent(){Map<String,Object> q=new HashMap<>(source);q.put("earned_marks",4);assertTrue(DigitalStudySmartExamFence.same(q,source));}
    @Test public void changedIdentityOrMarksRejected(){
        Map<String,Object> q=new HashMap<>(source);q.put("earned_marks",3);assertFalse(DigitalStudySmartExamFence.same(q,source));
        q=new HashMap<>(source);q.put("attempt_id","other");assertFalse(DigitalStudySmartExamFence.same(q,source));
        q=new HashMap<>(source);q.put("subject_name","English");assertFalse(DigitalStudySmartExamFence.same(q,source));
    }
    @Test public void extraOrMissingFieldsRejected(){
        Map<String,Object> q=new HashMap<>(source);q.put("answers","private");assertFalse(DigitalStudySmartExamFence.same(q,source));
        q=new HashMap<>(source);q.remove("earned_marks");assertFalse(DigitalStudySmartExamFence.same(q,source));
    }
    @Test public void coercionAndEmptyRejected(){
        Map<String,Object> q=new HashMap<>(source);q.put("earned_marks",4.0);assertFalse(DigitalStudySmartExamFence.same(q,source));
        q.put("earned_marks","4");assertFalse(DigitalStudySmartExamFence.same(q,source));
        assertFalse(DigitalStudySmartExamFence.same(Collections.emptyMap(),Collections.emptyMap()));
        assertFalse(DigitalStudySmartExamFence.same(null,source));
    }
}
