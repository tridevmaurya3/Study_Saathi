package com.tridev.studysaathi.data.exam;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.tridev.studysaathi.family.DigitalStudyTextChunks;
import org.junit.*;
import org.junit.runner.RunWith;
import java.io.File;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class SmartExamProvenanceTest {
    private Context context;
    private String preferenceName;
    private SharedPreferences prefs;
    private File directory;
    private SmartExamResultStore store;
    private final String owner=DigitalStudyTextChunks.digest("owner"),other=DigitalStudyTextChunks.digest("other");
    private final AtomicReference<String> current=new AtomicReference<>(owner);
    @Before public void setup(){
        context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        preferenceName="exam-provenance-test-"+UUID.randomUUID();
        prefs=context.getSharedPreferences(preferenceName,Context.MODE_PRIVATE);
        directory=new File(context.getNoBackupFilesDir(),preferenceName);
        store=new SmartExamResultStore(prefs,directory,current::get);
    }
    @After public void close(){
        context.deleteSharedPreferences(preferenceName);
        File[] files=directory.listFiles();if(files!=null)for(File f:files)f.delete();directory.delete();
    }
    private ExamRules.Session attempt(int id,long student,long created,String host){
        ExamRules.Question q=new ExamRules.Question("प्रश्न","mcq",Arrays.asList("A","B"),"A","Explanation",4,1,"private reference");
        ExamRules.Session s=new ExamRules.Session(Collections.singletonList(q),"संस्कृत","पाठ",60,1000);
        s.resultId=String.format(Locale.ROOT,"11111111-1111-1111-1111-%012d",id);
        s.resultProfileId=student;s.resultProfileCreatedAt=created;s.resultHostKey=host;s.resultSubmittedWallTime=5000;
        s.answer(0,"A",1001);s.submit(2000);return s;
    }
    @Test public void exactHostAndStudentPagedReplay(){
        assertTrue(store.save(attempt(1,1,100,owner)));assertTrue(store.save(attempt(2,1,100,owner)));
        assertTrue(store.save(attempt(3,2,200,owner)));
        SmartExamResultStore.OwnedPage first=store.listOwned(1,100,owner,"",1);
        assertEquals(1,first.rows.size());assertTrue(first.hasMore);
        SmartExamResultStore reopened=new SmartExamResultStore(prefs,directory,current::get);
        SmartExamResultStore.OwnedPage second=reopened.listOwned(1,100,owner,first.after,1);
        assertEquals(1,second.rows.size());assertFalse(second.hasMore);assertNotEquals(first.after,second.after);
        assertTrue(reopened.listOwned(1,100,other,"",100).rows.isEmpty());
        assertTrue(reopened.listOwned(1,999,owner,"",100).rows.isEmpty());
        assertFalse(first.rows.get(0).containsKey("resultHostKey"));assertFalse(first.rows.get(0).containsKey("answers"));
    }
    @Test public void noLegacyAdoptionOrAccountSwitch(){
        ExamRules.Session old=attempt(1,1,100,null);assertTrue(store.save(old));
        old.resultHostKey=owner;assertTrue(store.save(old)); // cannot bind an already stored result
        ExamRules.Session switched=attempt(2,1,100,owner);current.set(other);assertTrue(store.save(switched));
        assertEquals(2,store.list(1,100).size());
        assertTrue(store.listOwned(1,100,owner,"",100).rows.isEmpty());
        assertTrue(store.listOwned(1,100,other,"",100).rows.isEmpty());
    }
    @Test public void mutatedPayloadAndMissingEvidenceFailClosed(){
        ExamRules.Session s=attempt(1,1,100,owner);assertTrue(store.save(s));
        String key="1:100:"+s.resultId;
        String old=prefs.getString(key,"");
        assertTrue(prefs.edit().putString(key,old.replace("पाठ","अन्य")).commit());
        assertTrue(store.listOwned(1,100,owner,"",100).rows.isEmpty());
        assertEquals(1,store.list(1,100).size());
        File[] files=directory.listFiles();assertNotNull(files);assertEquals(1,files.length);assertTrue(files[0].delete());
        assertTrue(prefs.edit().putString(key,old).commit());
        assertTrue(store.listOwned(1,100,owner,"",100).rows.isEmpty());
    }
    @Test public void exactAttemptLookupAfterRestartAndWrongIdentity(){
        ExamRules.Session s=attempt(1,1,100,owner);
        assertTrue(store.save(s));assertTrue(store.save(attempt(2,2,200,owner)));
        SmartExamResultStore reopened=new SmartExamResultStore(prefs,directory,current::get);
        Map<String,Object> found=reopened.findOwned(1,100,owner,s.resultId);
        assertEquals(s.resultId,found.get("attempt_id"));
        assertFalse(found.containsKey("answers"));
        assertTrue(reopened.findOwned(1,100,other,s.resultId).isEmpty());
        assertTrue(reopened.findOwned(2,200,owner,s.resultId).isEmpty());
        assertTrue(reopened.findOwned(1,999,owner,s.resultId).isEmpty());
        assertTrue(reopened.findOwned(1,100,owner,"invalid").isEmpty());
        assertTrue(reopened.findOwned(1,100,owner,attempt(9,1,100,owner).resultId).isEmpty());
    }
    @Test public void exactLookupRejectsModifiedAndLegacyPayload(){
        ExamRules.Session s=attempt(1,1,100,owner);assertTrue(store.save(s));
        String key="1:100:"+s.resultId;
        String raw=prefs.getString(key,"");
        assertTrue(prefs.edit().putString(key,raw.replace("पाठ","अन्य")).commit());
        assertTrue(store.findOwned(1,100,owner,s.resultId).isEmpty());
        ExamRules.Session legacy=attempt(2,1,100,null);assertTrue(store.save(legacy));
        assertTrue(store.findOwned(1,100,owner,legacy.resultId).isEmpty());
        assertEquals(2,store.list(1,100).size());
    }
}
