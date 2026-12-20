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
public class DigitalStudyApprovalWithdrawalJournalTest {
    private SupportSQLiteOpenHelper helper;
    private SupportSQLiteDatabase db;
    @Before public void setup(){
        helper=new FrameworkSQLiteOpenHelperFactory().create(SupportSQLiteOpenHelper.Configuration
            .builder(InstrumentationRegistry.getInstrumentation().getTargetContext())
            .callback(new SupportSQLiteOpenHelper.Callback(1){
                @Override public void onCreate(@NonNull SupportSQLiteDatabase d){
                    d.execSQL("CREATE TABLE student_profiles(profile_id INTEGER PRIMARY KEY,created_at INTEGER)");
                    d.execSQL("CREATE TABLE school_curriculum_profiles(profile_id INTEGER PRIMARY KEY)");
                    d.execSQL("CREATE TABLE school_subjects(subject_row_id INTEGER PRIMARY KEY,profile_id INTEGER)");
                    d.execSQL("CREATE TABLE school_books(book_row_id INTEGER PRIMARY KEY,subject_row_id INTEGER)");
                    d.execSQL("CREATE TABLE school_book_chapters(chapter_row_id INTEGER PRIMARY KEY,book_row_id INTEGER,created_at INTEGER)");
                    d.execSQL("CREATE TABLE school_book_chapter_contents(content_row_id INTEGER PRIMARY KEY,chapter_row_id INTEGER,created_at INTEGER,parent_approved INTEGER,review_status TEXT,chapter_introduction_english TEXT,chapter_introduction_hindi TEXT,detailed_explanation_english TEXT,detailed_explanation_hindi TEXT,chapter_summary_english TEXT,chapter_summary_hindi TEXT)");
                }
                @Override public void onUpgrade(@NonNull SupportSQLiteDatabase d,int from,int to){}
            }).build());
        db=helper.getWritableDatabase();
        db.execSQL("INSERT INTO student_profiles VALUES(1,100),(2,200)");
        db.execSQL("INSERT INTO school_curriculum_profiles VALUES(1),(2)");
        db.execSQL("INSERT INTO school_subjects VALUES(10,1),(20,2)");
        db.execSQL("INSERT INTO school_books VALUES(11,10),(21,20)");
        db.execSQL("INSERT INTO school_book_chapters VALUES(31,11,300),(32,21,301)");
        db.execSQL("INSERT INTO school_book_chapter_contents VALUES(41,31,400,1,'APPROVED','Lesson','','','','',''),(42,32,401,0,'DRAFT','Other','','','','','')");
    }
    @After public void cleanup(){helper.close();}
    private void withdraw(boolean commit){
        db.beginTransaction();
        try{
            DigitalStudyApprovalWithdrawalJournal.record(db,"host",31);
            db.execSQL("UPDATE school_book_chapter_contents SET parent_approved=0,review_status='REJECTED' WHERE content_row_id=41");
            if(commit)db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    private List<String> scan(String host,long profile,long created,List<String> scopes){
        List<String> rows=new ArrayList<>();
        db.beginTransaction();
        try{
            DigitalStudyApprovalWithdrawalJournal.visitWithdrawn(db,host,profile,created,scopes,
                (t,k,p,pk)->{rows.add(t+":"+k+"->"+pk);return true;});
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        return rows;
    }
    private List<String> own(){return scan("host",1,100,Arrays.asList("curriculum","digital_content"));}
    @Test public void onlyCommittedExactWithdrawal(){
        withdraw(false);assertTrue(own().isEmpty());
        withdraw(true);assertEquals(Collections.singletonList("school_book_chapter_contents:41:400->31:300"),own());
        assertTrue(scan("other",1,100,Arrays.asList("curriculum","digital_content")).isEmpty());
        assertTrue(scan("host",2,200,Arrays.asList("curriculum","digital_content")).isEmpty());
        assertTrue(scan("host",1,99,Arrays.asList("curriculum","digital_content")).isEmpty());
        assertTrue(scan("host",1,100,Collections.singletonList("digital_content")).isEmpty());
    }
    @Test public void missingOrReusedRowsDoNotProveWithdrawal(){
        withdraw(true);
        db.execSQL("UPDATE school_book_chapter_contents SET created_at=999 WHERE content_row_id=41");
        assertTrue(own().isEmpty());
        db.execSQL("DELETE FROM school_book_chapter_contents WHERE content_row_id=41");
        assertTrue(own().isEmpty());
    }
    @Test public void reapprovalClearsEvidenceEvenWithoutWorker(){
        withdraw(true);
        db.beginTransaction();
        try{
            db.execSQL("UPDATE school_book_chapter_contents SET parent_approved=1,review_status='APPROVED' WHERE content_row_id=41");
            DigitalStudyApprovalWithdrawalJournal.clearChapter(db,"host",31);
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        db.execSQL("UPDATE school_book_chapter_contents SET parent_approved=0,review_status='DRAFT' WHERE content_row_id=41");
        assertTrue(own().isEmpty());
    }
    @Test public void receiptRequiredAndPendingChainPreserved() throws Exception{
        android.content.Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        java.io.File f=new java.io.File(c.getNoBackupFilesDir(),"withdrawal-"+java.util.UUID.randomUUID()+".db");
        String p="demo",o="owner",l="11111111111111111111111111111111",
                s="22222222222222222222222222222222",r="33333333333333333333333333333333",
                parent="44444444444444444444444444444444",other="55555555555555555555555555555555";
        try(DigitalStudyOutbox q=new DigitalStudyOutbox(c,f)){
            assertEquals(-1,q.captureApprovalWithdrawal(p,o,l,s,r,parent));
            long seq=q.enqueue(p,o,l,s,r,parent,DigitalStudyContentCapture.CONTENT,
                    java.util.Collections.singletonMap("chapter_introduction_english","Lesson"),false,0);
            assertEquals(-2,q.captureApprovalWithdrawal(p,o,l,s,r,parent));
            try(android.database.Cursor cur=q.getReadableDatabase().rawQuery("SELECT * FROM digital_outbox WHERE seq=?",new String[]{Long.toString(seq)})){
                assertTrue(cur.moveToFirst());q.acknowledge(new DigitalStudyOutbox.Entry(cur),1);
            }
            assertEquals(-1,q.captureApprovalWithdrawal(p,o,other,s,r,parent));
            assertEquals(-1,q.captureApprovalWithdrawal(p,o,l,s,r,other));
            long tombstone=q.captureApprovalWithdrawal(p,o,l,s,r,parent);assertTrue(tombstone>0);
            assertEquals(-2,q.captureApprovalWithdrawal(p,o,l,s,r,parent));
            try(android.database.Cursor cur=q.getReadableDatabase().rawQuery("SELECT * FROM digital_outbox WHERE seq=?",new String[]{Long.toString(tombstone)})){
                assertTrue(cur.moveToFirst());DigitalStudyOutbox.Entry entry=new DigitalStudyOutbox.Entry(cur);
                assertTrue(entry.deleted);assertEquals(1,entry.expectedRevision);assertTrue(entry.row().isEmpty());
                q.acknowledge(entry,2);
            }
            assertEquals(-1,q.captureApprovalWithdrawal(p,o,l,s,r,parent));
            assertEquals(0,q.summary(p,o,l).pending);
        }finally{android.database.sqlite.SQLiteDatabase.deleteDatabase(f);}
    }
}
