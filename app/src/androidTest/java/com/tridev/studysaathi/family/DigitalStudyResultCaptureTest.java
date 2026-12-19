package com.tridev.studysaathi.family;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.HashMap;
import java.util.Map;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class DigitalStudyResultCaptureTest {
    private Map<String,Object> record(){
        Map<String,Object> row=new HashMap<>();
        row.put("attempt_id","74a57d0c-f42e-4c92-bf4c-5797aee05704");
        row.put("subject_name","संस्कृत");row.put("chapter_title","पाठ");
        row.put("total_questions",4);row.put("correct_answers",1);row.put("wrong_answers",1);
        row.put("skipped_answers",1);row.put("pending_review",1);
        row.put("earned_marks",5);row.put("total_marks",20);row.put("score_percent",25);
        row.put("duration_seconds",180);row.put("elapsed_seconds",120);row.put("submitted_at",1000L);
        return row;
    }
    @Test public void digitalOnly(){
        Map<String,Object> row=record();
        row.put("written_answer","private");row.put("profile_id",10);row.put("image",new byte[]{1});
        Map<String,Object> result=DigitalStudyResultCapture.projectSmart(row);
        assertEquals(14,result.size());assertFalse(result.containsKey("written_answer"));
        assertFalse(result.containsKey("profile_id"));assertFalse(result.containsKey("image"));
        assertEquals("संस्कृत",result.get("subject_name"));
    }
    @Test(expected=IllegalArgumentException.class) public void conflictingCounts(){
        Map<String,Object> row=record();row.put("correct_answers",4);
        DigitalStudyResultCapture.projectSmart(row);
    }
    @Test(expected=IllegalArgumentException.class) public void privateReference(){
        Map<String,Object> row=record();row.put("subject_name","file:///storage/private.pdf");
        DigitalStudyResultCapture.projectSmart(row);
    }
    private Map<String,Object> quiz(){
        Map<String,Object> q=new HashMap<>();
        q.put("education_board","CBSE");q.put("student_class","6");
        q.put("subject_name","संस्कृत");q.put("chapter_title","पाठ");
        q.put("correct_answers",2);q.put("total_questions",3);
        q.put("percentage",67);q.put("attempted_at",1000L);
        return q;
    }
    @Test public void quizAllowlistAndRounding(){
        Map<String,Object> q=quiz();q.put("profile_id",1);q.put("source_key","private");
        Map<String,Object> projected=DigitalStudyResultCapture.projectQuiz(q);
        assertEquals(8,projected.size());assertFalse(projected.containsKey("profile_id"));
        assertFalse(projected.containsKey("source_key"));
    }
    @Test(expected=IllegalArgumentException.class) public void incorrectQuizPercentage(){
        Map<String,Object> q=quiz();q.put("percentage",90);
        DigitalStudyResultCapture.projectQuiz(q);
    }
}
