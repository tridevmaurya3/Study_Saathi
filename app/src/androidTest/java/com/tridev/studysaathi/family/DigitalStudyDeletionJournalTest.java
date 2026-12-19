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
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

/** Isolated in-memory source DB, never touches the real student records. */
@RunWith(AndroidJUnit4.class)
public class DigitalStudyDeletionJournalTest {
    private SupportSQLiteOpenHelper helper;
    private SupportSQLiteDatabase db;
    @Before public void setup() {
        helper=new FrameworkSQLiteOpenHelperFactory().create(SupportSQLiteOpenHelper.Configuration
                .builder(InstrumentationRegistry.getInstrumentation().getTargetContext())
                .callback(new SupportSQLiteOpenHelper.Callback(1) {
                    @Override public void onCreate(@NonNull SupportSQLiteDatabase database) {
                        database.execSQL("CREATE TABLE student_profiles(profile_id INTEGER PRIMARY KEY,created_at INTEGER NOT NULL)");
                        database.execSQL("CREATE TABLE lesson_progress(progress_key TEXT PRIMARY KEY,profile_id INTEGER NOT NULL)");
                    }
                    @Override public void onUpgrade(@NonNull SupportSQLiteDatabase database,int oldVersion,int newVersion) {}
                }).build());
        db=helper.getWritableDatabase();
        db.execSQL("INSERT INTO student_profiles VALUES(7,100),(8,200)");
        db.execSQL("INSERT INTO lesson_progress VALUES('lesson-a',7),('lesson-b',8)");
    }
    @After public void cleanup(){helper.close();}
    private void remove(boolean commit) {
        db.beginTransaction();
        try {
            DigitalStudyDeletionJournal.record(db,"host",7);
            db.execSQL("DELETE FROM lesson_progress WHERE profile_id=7");
            db.execSQL("DELETE FROM student_profiles WHERE profile_id=7");
            if(commit)db.setTransactionSuccessful();
        } finally {db.endTransaction();}
    }
    private List<String> evidence(String host,long profile,long created) {
        List<String> results=new ArrayList<>();
        DigitalStudyDeletionJournal.visitAbsent(db,host,profile,created,(table,key)->{results.add(table+":"+key);return true;});
        return results;
    }
    @Test public void committedProfileDeleteHasOnlyExactHostAndStudentKeys() {
        remove(true);
        assertEquals(java.util.Arrays.asList("lesson_progress:lesson-a","student_profiles:profile"),evidence("host",7,100));
        assertTrue(evidence("other",7,100).isEmpty());
        assertTrue(evidence("host",7,101).isEmpty());
        assertTrue(evidence("host",8,200).isEmpty());
    }
    @Test public void rollbackOrMissingRowAloneNeverProvesDeletion() {
        remove(false);
        db.execSQL("DELETE FROM student_profiles WHERE profile_id=7");
        assertTrue(evidence("host",7,100).isEmpty());
    }
    @Test public void restoredExactIdentityRetiresMarkerButReusedIdDoesNot() {
        remove(true);
        db.execSQL("INSERT INTO student_profiles VALUES(7,999)");
        DigitalStudyDeletionJournal.clearIfRestored(db,"host",7,100);
        assertEquals(2,evidence("host",7,100).size());
        db.execSQL("UPDATE student_profiles SET created_at=100 WHERE profile_id=7");
        assertTrue(evidence("host",7,100).isEmpty());
        DigitalStudyDeletionJournal.clearIfRestored(db,"host",7,100);
        db.execSQL("DELETE FROM student_profiles WHERE profile_id=7");
        assertTrue(evidence("host",7,100).isEmpty());
    }
    @Test(expected=IllegalStateException.class) public void markerCannotBeWrittenOutsideTransaction() {
        DigitalStudyDeletionJournal.record(db,"host",7);
    }
}
