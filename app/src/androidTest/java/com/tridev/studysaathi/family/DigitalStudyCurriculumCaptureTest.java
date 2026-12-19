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
public class DigitalStudyCurriculumCaptureTest {
    private SupportSQLiteOpenHelper helper;
    private SupportSQLiteDatabase db;
    private final List<String> keys = new ArrayList<>();
    private final List<Map<String,Object>> data = new ArrayList<>();

    @Before public void setup() {
        helper = new FrameworkSQLiteOpenHelperFactory().create(SupportSQLiteOpenHelper.Configuration
            .builder(InstrumentationRegistry.getInstrumentation().getTargetContext())
            .callback(new SupportSQLiteOpenHelper.Callback(1) {
                @Override public void onCreate(@NonNull SupportSQLiteDatabase d) {
                    d.execSQL("CREATE TABLE student_profiles(profile_id INTEGER PRIMARY KEY,created_at INTEGER)");
                    d.execSQL("CREATE TABLE school_curriculum_profiles(profile_id INTEGER PRIMARY KEY,education_board TEXT,school_pattern TEXT,section TEXT,academic_session TEXT,study_medium TEXT,school_name TEXT)");
                    d.execSQL("CREATE TABLE school_subjects(subject_row_id INTEGER PRIMARY KEY,profile_id INTEGER,created_at INTEGER,subject_id TEXT,subject_name_english TEXT,subject_name_hindi TEXT,subject_code TEXT,book_name TEXT,book_code TEXT,publisher_name TEXT)");
                    d.execSQL("CREATE TABLE school_books(book_row_id INTEGER PRIMARY KEY,subject_row_id INTEGER,created_at INTEGER,book_id TEXT,book_title TEXT,book_subtitle TEXT,author_name TEXT,publisher_name TEXT,edition_name TEXT,publication_year TEXT,academic_session TEXT,class_name TEXT,education_board TEXT,study_medium TEXT,isbn_10 TEXT,isbn_13 TEXT,book_code TEXT,detected_cover_text TEXT,cover_image_url TEXT,private_pdf BLOB)");
                }
                @Override public void onUpgrade(@NonNull SupportSQLiteDatabase d,int oldVersion,int newVersion) {}
            }).build());
        db = helper.getWritableDatabase();
        db.execSQL("INSERT INTO student_profiles VALUES(1,100),(2,200)");
        db.execSQL("INSERT INTO school_curriculum_profiles VALUES(1,'CBSE','School','A','2026','Hindi','private school'),(2,'Other','School','B','2026','English','other school')");
        db.execSQL("INSERT INTO school_subjects VALUES(10,1,101,'math','Math','गणित','M','Book','B','Publisher'),(20,2,201,'math','Other','अन्य','M','Book','B','Publisher')");
        db.execSQL("INSERT INTO school_books VALUES(11,10,102,'book','Math book','','Author','Publisher','1','2026','2026','6','CBSE','Hindi','','','B','पाठ','file:///storage/secret.pdf',X'AA'),(21,20,202,'book','Other book','','Author','Publisher','1','2026','2026','6','CBSE','English','','','B','other','content://secret',X'BB')");
    }
    @After public void cleanup(){ helper.close(); }

    private boolean capture(long student,long created,List<?> scopes) {
        return DigitalStudyCurriculumCapture.capture(db,student,created,scopes,()->false,
            (table,key,parentTable,parentKey,fields)->{
                keys.add(table+":"+key+"->"+parentTable+":"+parentKey);
                data.add(fields);
                return true;
            });
    }

    @Test public void exactStudentAndHierarchyWithOnlyAllowedFields() {
        assertTrue(capture(1,100,Collections.singletonList("curriculum")));
        assertEquals(Arrays.asList("school_curriculum_profiles:curriculum->:",
            "school_subjects:10:101->school_curriculum_profiles:curriculum",
            "school_books:11:102->school_subjects:10:101"),keys);
        assertEquals("A",data.get(0).get("section"));
        assertEquals("गणित",data.get(1).get("subject_name_hindi"));
        assertEquals("पाठ",data.get(2).get("detected_cover_text"));
        assertFalse(data.get(0).containsKey("school_name"));
        assertFalse(data.get(2).containsKey("cover_image_url"));
        assertFalse(data.get(2).containsKey("private_pdf"));
        assertFalse(data.get(2).containsKey("book_row_id"));
        assertFalse(data.get(2).containsKey("created_at"));
        db.execSQL("UPDATE school_books SET book_title='Updated' WHERE book_row_id=11");
        List<String> previous = new ArrayList<>(keys);
        keys.clear(); data.clear();
        assertTrue(capture(1,100,Collections.singletonList("curriculum")));
        assertEquals(previous,keys);
        assertEquals("Updated",data.get(2).get("book_title"));
    }

    @Test public void noPermissionOrWrongIdentityEmitsNothing() {
        assertFalse(capture(1,100,Collections.singletonList("profile")));
        assertFalse(capture(1,200,Collections.singletonList("curriculum")));
        assertTrue(keys.isEmpty());
        assertTrue(data.isEmpty());
    }

    @Test public void cancellationStopsBeforeAnyRead() {
        assertFalse(DigitalStudyCurriculumCapture.capture(db,1,100,Collections.singletonList("curriculum"),()->true,
            (table,key,parentTable,parentKey,fields)->{fail("Unexpected record");return true;}));
    }

    @Test(expected=IllegalArgumentException.class) public void fileReferenceInAllowedFieldRejected() {
        db.execSQL("UPDATE school_books SET detected_cover_text='content://private/image' WHERE book_row_id=11");
        capture(1,100,Collections.singletonList("curriculum"));
    }
}
