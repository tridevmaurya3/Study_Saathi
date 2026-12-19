package com.tridev.studysaathi.family;

import androidx.annotation.NonNull;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.sqlite.db.SupportSQLiteOpenHelper;
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class DigitalStudyContentDeletionJournalTest {
    private SupportSQLiteOpenHelper helper;
    private SupportSQLiteDatabase db;
    @Before public void setup() {
        helper = new FrameworkSQLiteOpenHelperFactory().create(SupportSQLiteOpenHelper.Configuration
            .builder(InstrumentationRegistry.getInstrumentation().getTargetContext())
            .callback(new SupportSQLiteOpenHelper.Callback(1) {
                @Override public void onConfigure(@NonNull SupportSQLiteDatabase d) {d.setForeignKeyConstraintsEnabled(true);}
                @Override public void onCreate(@NonNull SupportSQLiteDatabase d) {
                    d.execSQL("CREATE TABLE student_profiles(profile_id INTEGER PRIMARY KEY,created_at INTEGER)");
                    d.execSQL("CREATE TABLE school_curriculum_profiles(profile_id INTEGER PRIMARY KEY REFERENCES student_profiles(profile_id) ON DELETE CASCADE)");
                    d.execSQL("CREATE TABLE school_subjects(subject_row_id INTEGER PRIMARY KEY,profile_id INTEGER REFERENCES school_curriculum_profiles(profile_id) ON DELETE CASCADE,created_at INTEGER)");
                    d.execSQL("CREATE TABLE school_books(book_row_id INTEGER PRIMARY KEY,subject_row_id INTEGER REFERENCES school_subjects(subject_row_id) ON DELETE CASCADE,created_at INTEGER)");
                    d.execSQL("CREATE TABLE school_book_chapters(chapter_row_id INTEGER PRIMARY KEY,book_row_id INTEGER REFERENCES school_books(book_row_id) ON DELETE CASCADE,created_at INTEGER)");
                    d.execSQL("CREATE TABLE school_book_chapter_contents(content_row_id INTEGER PRIMARY KEY,chapter_row_id INTEGER REFERENCES school_book_chapters(chapter_row_id) ON DELETE CASCADE,created_at INTEGER)");
                    d.execSQL("CREATE TABLE school_book_chapter_pages(chapter_page_row_id INTEGER PRIMARY KEY,chapter_row_id INTEGER REFERENCES school_book_chapters(chapter_row_id) ON DELETE CASCADE,created_at INTEGER)");
                }
                @Override public void onUpgrade(@NonNull SupportSQLiteDatabase d,int oldVersion,int newVersion) {}
            }).build());
        db = helper.getWritableDatabase();
        db.execSQL("INSERT INTO student_profiles VALUES(1,100),(2,200)");
        db.execSQL("INSERT INTO school_curriculum_profiles VALUES(1),(2)");
        db.execSQL("INSERT INTO school_subjects VALUES(10,1,101),(20,2,201)");
        db.execSQL("INSERT INTO school_books VALUES(11,10,102),(12,10,103),(21,20,202)");
        db.execSQL("INSERT INTO school_book_chapters VALUES(31,11,300),(32,12,301),(33,21,302)");
        db.execSQL("INSERT INTO school_book_chapter_contents VALUES(41,31,400),(42,32,401),(43,33,402)");
        db.execSQL("INSERT INTO school_book_chapter_pages VALUES(51,31,500),(52,31,501),(53,32,502),(54,33,503)");
    }
    @After public void cleanup(){ helper.close(); }
    private void remove(String table,long id,String sql,boolean commit) {
        db.beginTransaction();
        try {
            DigitalStudyContentDeletionJournal.record(db,"host",table,id);
            db.execSQL(sql);
            if(commit)db.setTransactionSuccessful();
        } finally {db.endTransaction();}
    }
    private List<String> scan(String host,long profile,long created,List<?> scopes) {
        List<String> result=new ArrayList<>();
        DigitalStudyContentDeletionJournal.visitAbsent(db,host,profile,created,scopes,
            (table,key,parentTable,parentKey)->{result.add(table+":"+key+"->"+parentTable+":"+parentKey);return true;});
        return result;
    }
    private List<String> own(){return scan("host",1,100,Arrays.asList("curriculum","digital_content"));}
    @Test public void chapterCascadeAndIsolation(){
        remove("school_book_chapters",31,"DELETE FROM school_book_chapters WHERE chapter_row_id=31",true);
        assertEquals(4,own().size());
        assertEquals("school_book_chapters:31:300->school_books:11:102",own().get(3));
        assertTrue(scan("host",2,200,Arrays.asList("curriculum","digital_content")).isEmpty());
        assertTrue(scan("other",1,100,Arrays.asList("curriculum","digital_content")).isEmpty());
        assertTrue(scan("host",1,100,Collections.singletonList("digital_content")).isEmpty());
    }
    @Test public void singlePageAndExactRestore(){
        remove("school_book_chapter_pages",51,"DELETE FROM school_book_chapter_pages WHERE chapter_page_row_id=51",true);
        assertEquals(Collections.singletonList("school_book_chapter_pages:51:500->school_book_chapters:31:300"),own());
        db.execSQL("INSERT INTO school_book_chapter_pages VALUES(51,31,500)");
        assertTrue(own().isEmpty());
        db.execSQL("DELETE FROM school_book_chapter_pages WHERE chapter_page_row_id=51");
        assertTrue(own().isEmpty());
    }
    @Test public void bookCascadeAndRollback(){
        remove("school_books",11,"DELETE FROM school_books WHERE book_row_id=11",false);
        assertTrue(own().isEmpty());
        remove("school_books",11,"DELETE FROM school_books WHERE book_row_id=11",true);
        assertEquals(4,own().size());
    }
}
