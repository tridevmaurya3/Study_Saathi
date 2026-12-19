package com.tridev.studysaathi.data.ai;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.tridev.studysaathi.data.exam.ExamRules;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class SmartExamBatchRegressionTest {
    @Test public void emptyResponseRetriesThenCompletesUniquePaperAndMarks() {
        String evidence="[[VERIFIED_BOOK_PAGE page=7]]\nPlants make food using sunlight.\n[[END_VERIFIED_BOOK_PAGE]]";
        AtomicInteger calls=new AtomicInteger(), sequence=new AtomicInteger();
        List<Integer> progress=new ArrayList<>();
        List<ExamRules.Question> result=new ArrayList<>();
        SmartExamGenerator.generateWithTransport("Science","Food","6","English",evidence,10,23,"Mixed","fill",
                new SmartExamGenerator.Callback(){
                    public void ready(List<ExamRules.Question> paper){result.addAll(paper);}
                    public void error(String error){fail(error);}
                    public void progress(int verified,int total){assertEquals(10,total);progress.add(verified);}
                },
                (prompt, callback)->{
                    if(calls.incrementAndGet()==1){callback.onError(CloudflareStudyTutor.errorForStatus(502));return;}
                    int size=prompt.contains("Return exactly 1 NEW")?1:3;
                    try{
                        JSONArray paper=new JSONArray();
                        for(int i=0;i<size;i++){
                            int q=sequence.incrementAndGet();
                            paper.put(new JSONObject().put("question","Fill in blank "+q+": Plants make food using ___.")
                                    .put("type","fill").put("options",new JSONArray()).put("answer","sunlight")
                                    .put("explanation","Plants use sunlight.").put("page",7).put("evidence","Plants make food using sunlight."));
                        }
                        callback.onSuccess(SmartTutorAnswerResult.fromCloudflare(paper.toString(),"test"));
                    }catch(Exception e){throw new AssertionError(e);}
                });
        assertEquals(5,calls.get());
        assertEquals(Arrays.asList(0,3,6,9,10),progress);
        assertEquals(10,result.size());
        assertEquals(23,result.stream().mapToInt(q->q.marks).sum());
        assertEquals(10,result.stream().map(q->q.text).distinct().count());
    }
    @Test public void cancellationStopsFurtherBatches() {
        AtomicInteger calls=new AtomicInteger();
        SmartExamGenerator.generateWithTransport("Science","Food","6","English","Plants use sunlight.",5,10,"Mixed","fill",
                new SmartExamGenerator.Callback(){
                    public boolean isActive(){return false;}
                    public void ready(List<ExamRules.Question> paper){fail("Cancelled paper delivered");}
                    public void error(String error){fail("Cancelled paper failed");}
                },(prompt,callback)->calls.incrementAndGet());
        assertEquals(0,calls.get());
    }
}
