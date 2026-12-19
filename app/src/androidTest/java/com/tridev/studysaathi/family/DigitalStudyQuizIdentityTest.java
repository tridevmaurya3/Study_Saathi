package com.tridev.studysaathi.family;

import androidx.annotation.NonNull;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.sqlite.db.SupportSQLiteOpenHelper;
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.*;
import org.junit.runner.RunWith;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class DigitalStudyQuizIdentityTest {
    private SupportSQLiteOpenHelper helper;
    private SupportSQLiteDatabase db;
    private final String owner=DigitalStudyQuizIdentity.hostKey("host");
    private final List<String> scopes=Collections.singletonList("quiz_results");

    @Before public void setup(){
        helper=new FrameworkSQLiteOpenHelperFactory().create(SupportSQLiteOpenHelper.Configuration
                .builder(InstrumentationRegistry.getInstrumentation().getTargetContext())
                .callback(new SupportSQLiteOpenHelper.Callback(1){
                    @Override public void onCreate(@NonNull SupportSQLiteDatabase d){
                        d.execSQL("CREATE TABLE student_profiles(profile_id INTEGER PRIMARY KEY,created_at INTEGER,is_active INTEGER)");
                        d.execSQL("CREATE TABLE quiz_attempts(attempt_id INTEGER PRIMARY KEY,profile_id INTEGER,education_board TEXT,student_class TEXT,subject_name TEXT,chapter_title TEXT,correct_answers INTEGER,total_questions INTEGER,percentage INTEGER,attempted_at INTEGER)");
                    }
                    @Override public void onUpgrade(@NonNull SupportSQLiteDatabase d,int a,int b){}
                }).build());
        db=helper.getWritableDatabase();
        db.execSQL("INSERT INTO student_profiles VALUES(1,100,1),(2,200,0)");
    }
    @After public void close(){helper.close();}
    private void insert(long id,long student){
        db.execSQL("INSERT INTO quiz_attempts VALUES(?,?,'CBSE','6','संस्कृत','पाठ',2,4,50,1000)",new Object[]{id,student});
    }
    private boolean bind(long id,long profile,long created,String current,boolean commit){
        db.beginTransaction();
        try{
            boolean result=DigitalStudyQuizIdentity.record(db,DigitalStudyQuizIdentity.start(owner,profile,created),current,id);
            if(commit)db.setTransactionSuccessful();
            return result;
        }finally{db.endTransaction();}
    }
    private DigitalStudyResultCapture.QuizPage page(String host,long profile,long created,List<?> scope,long after,int limit,List<String> keys){
        return DigitalStudyResultCapture.captureQuizPage(db,host,profile,created,scope,after,limit,()->false,
                (table,key,parentTable,parentKey,fields)->{
                    assertEquals("quiz_attempts",table);assertEquals(8,fields.size());
                    assertEquals("संस्कृत",fields.get("subject_name"));
                    assertFalse(fields.containsKey("profile_id"));assertFalse(fields.containsKey("attempt_id"));
                    keys.add(key);return true;
                });
    }
    @Test public void legacyAndScopedHistoryPagination(){
        insert(1,1);insert(2,1);insert(3,1);insert(4,2);
        assertTrue(bind(2,1,100,owner,true));assertTrue(bind(3,1,100,owner,true));
        assertFalse(bind(4,1,100,owner,true));
        List<String> keys=new ArrayList<>();
        DigitalStudyResultCapture.QuizPage first=page("host",1,100,scopes,0,1,keys);
        assertNotNull(first);assertTrue(first.hasMore);assertEquals(2,first.afterAttempt);
        DigitalStudyResultCapture.QuizPage second=page("host",1,100,scopes,first.afterAttempt,1,keys);
        assertNotNull(second);assertFalse(second.hasMore);assertEquals(3,second.afterAttempt);
        assertEquals(2,new HashSet<>(keys).size());
        List<String> replay=new ArrayList<>();
        page("host",1,100,scopes,0,100,replay);assertEquals(keys,replay);
        keys.clear();page("other",1,100,scopes,0,100,keys);assertTrue(keys.isEmpty());
        assertNull(page("host",1,999,scopes,0,100,keys));
        assertNull(page("host",1,100,Collections.singletonList("profile"),0,100,keys));
    }
    @Test public void accountSwitchRollbackAndRestoreInvalidation(){
        insert(1,1);insert(2,1);insert(3,1);
        assertFalse(bind(1,1,100,DigitalStudyQuizIdentity.hostKey("other"),true));
        assertTrue(bind(2,1,100,owner,false));
        assertTrue(bind(3,1,100,owner,true));
        List<String> keys=new ArrayList<>();page("host",1,100,scopes,0,100,keys);assertEquals(1,keys.size());
        db.execSQL("INSERT OR REPLACE INTO quiz_attempts VALUES(3,1,'CBSE','6','संस्कृत','पाठ',2,4,50,1000)");
        keys.clear();page("host",1,100,scopes,0,100,keys);assertTrue(keys.isEmpty());
        insert(4,1);assertTrue(bind(4,1,100,owner,true));
        db.execSQL("INSERT OR REPLACE INTO student_profiles VALUES(1,100,1)");
        page("host",1,100,scopes,0,100,keys);assertTrue(keys.isEmpty());
        try(android.database.Cursor c=db.query("SELECT COUNT(*) FROM quiz_attempts")){assertTrue(c.moveToFirst());assertEquals(4,c.getInt(0));}
    }
    @Test public void cancellationReturnsNoPage(){
        insert(1,1);assertTrue(bind(1,1,100,owner,true));
        assertNull(DigitalStudyResultCapture.captureQuizPage(db,"host",1,100,scopes,0,1,()->false,
                (table,key,parentTable,parentKey,fields)->false));
    }
}
