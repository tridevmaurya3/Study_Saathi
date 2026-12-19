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
public class DigitalStudyCurriculumDeletionJournalTest {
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
                }
                @Override public void onUpgrade(@NonNull SupportSQLiteDatabase d,int oldVersion,int newVersion) {}
            }).build());
        db = helper.getWritableDatabase();
        db.execSQL("INSERT INTO student_profiles VALUES(1,100),(2,200)");
        db.execSQL("INSERT INTO school_curriculum_profiles VALUES(1),(2)");
        db.execSQL("INSERT INTO school_subjects VALUES(10,1,101),(20,2,201)");
        db.execSQL("INSERT INTO school_books VALUES(11,10,102),(12,10,103),(21,20,202)");
    }
    @After public void cleanup(){ helper.close(); }
    private void remove(String table,long id,String sql,boolean commit) {
        db.beginTransaction();
        try {
            DigitalStudyCurriculumDeletionJournal.record(db,"host",table,id);
            db.execSQL(sql);
            if(commit)db.setTransactionSuccessful();
        } finally {db.endTransaction();}
    }
    private List<String> scan(String host,long profile,long created,List<?> scopes) {
        List<String> result=new ArrayList<>();
        DigitalStudyCurriculumDeletionJournal.visitAbsent(db,host,profile,created,scopes,
            (table,key,parentTable,parentKey)->{result.add(table+":"+key+"->"+parentTable+":"+parentKey);return true;});
        return result;
    }
    private List<String> own(){return scan("host",1,100,Collections.singletonList("curriculum"));}
    @Test public void subjectCascadeRecordsChildrenFirstAndIsolatesAccounts() {
        remove("school_subjects",10,"DELETE FROM school_subjects WHERE subject_row_id=10",true);
        assertEquals(Arrays.asList("school_books:11:102->school_subjects:10:101",
            "school_books:12:103->school_subjects:10:101","school_subjects:10:101->school_curriculum_profiles:curriculum"),own());
        assertTrue(scan("host",2,200,Collections.singletonList("curriculum")).isEmpty());
        assertTrue(scan("other",1,100,Collections.singletonList("curriculum")).isEmpty());
        assertTrue(scan("host",1,999,Collections.singletonList("curriculum")).isEmpty());
        assertTrue(scan("host",1,100,Collections.singletonList("profile")).isEmpty());
    }
    @Test public void singleBookDoesNotMarkSiblingOrParent() {
        remove("school_books",11,"DELETE FROM school_books WHERE book_row_id=11",true);
        assertEquals(Collections.singletonList("school_books:11:102->school_subjects:10:101"),own());
    }
    @Test public void curriculumCascadeIncludesRootEvenWhenStudentRemains() {
        remove("school_curriculum_profiles",1,"DELETE FROM school_curriculum_profiles WHERE profile_id=1",true);
        assertEquals(4,own().size());
        assertEquals("school_curriculum_profiles:curriculum->:",own().get(3));
    }
    @Test public void rollbackAndUnjournaledAbsenceDoNotProveDeletion() {
        remove("school_subjects",10,"DELETE FROM school_subjects WHERE subject_row_id=10",false);
        db.execSQL("DELETE FROM school_subjects WHERE subject_row_id=10");
        assertTrue(own().isEmpty());
    }
    @Test public void exactRestoreRetiresMarkerButReusedIdDoesNot() {
        remove("school_books",11,"DELETE FROM school_books WHERE book_row_id=11",true);
        db.execSQL("INSERT INTO school_books VALUES(11,10,999)");
        assertEquals(1,own().size());
        db.execSQL("UPDATE school_books SET created_at=102 WHERE book_row_id=11");
        assertTrue(own().isEmpty());
        db.execSQL("DELETE FROM school_books WHERE book_row_id=11");
        assertTrue(own().isEmpty());
    }
    @Test(expected=IllegalStateException.class) public void cannotRecordOutsideTransaction() {
        DigitalStudyCurriculumDeletionJournal.record(db,"host","school_books",11);
    }
}
