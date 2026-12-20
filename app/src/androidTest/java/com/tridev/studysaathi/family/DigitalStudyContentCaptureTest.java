package com.tridev.studysaathi.family;

import androidx.annotation.NonNull;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.sqlite.db.SupportSQLiteOpenHelper;
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class DigitalStudyContentCaptureTest {
    private SupportSQLiteOpenHelper helper;
    private SupportSQLiteDatabase db;
    private final List<String> keys=new ArrayList<>();
    private final List<Map<String,Object>> rows=new ArrayList<>();
    private static final List<String> SCOPES=Arrays.asList("curriculum","digital_content");

    @Before public void setup(){
        helper=new FrameworkSQLiteOpenHelperFactory().create(SupportSQLiteOpenHelper.Configuration
            .builder(InstrumentationRegistry.getInstrumentation().getTargetContext())
            .callback(new SupportSQLiteOpenHelper.Callback(1){
                @Override public void onCreate(@NonNull SupportSQLiteDatabase d){
                    d.execSQL("CREATE TABLE student_profiles(profile_id INTEGER PRIMARY KEY,created_at INTEGER)");
                    d.execSQL("CREATE TABLE school_curriculum_profiles(profile_id INTEGER PRIMARY KEY)");
                    d.execSQL("CREATE TABLE school_subjects(subject_row_id INTEGER PRIMARY KEY,profile_id INTEGER,created_at INTEGER)");
                    d.execSQL("CREATE TABLE school_books(book_row_id INTEGER PRIMARY KEY,subject_row_id INTEGER,created_at INTEGER)");
                    d.execSQL("CREATE TABLE school_book_chapters(chapter_row_id INTEGER PRIMARY KEY,book_row_id INTEGER,created_at INTEGER,chapter_id TEXT,chapter_number TEXT,chapter_title_english TEXT,chapter_title_hindi TEXT,chapter_subtitle TEXT,unit_name TEXT,chapter_description TEXT,learning_objectives TEXT,important_topics TEXT,private_scan BLOB,private_path TEXT)");
                    d.execSQL("CREATE TABLE school_book_chapter_contents(content_row_id INTEGER PRIMARY KEY,chapter_row_id INTEGER,created_at INTEGER,content_id TEXT,language_mode TEXT,chapter_introduction_english TEXT,chapter_introduction_hindi TEXT,detailed_explanation_english TEXT,detailed_explanation_hindi TEXT,key_points_english TEXT,key_points_hindi TEXT,important_terms_english TEXT,important_terms_hindi TEXT,worked_examples_english TEXT,worked_examples_hindi TEXT,real_life_examples_english TEXT,real_life_examples_hindi TEXT,common_mistakes_english TEXT,common_mistakes_hindi TEXT,chapter_summary_english TEXT,chapter_summary_hindi TEXT,practice_questions_json TEXT,content_source TEXT,review_status TEXT,parent_approved INTEGER NOT NULL DEFAULT 0,private_scan BLOB,private_path TEXT)");
                    d.execSQL("CREATE TABLE school_book_chapter_pages(chapter_page_row_id INTEGER PRIMARY KEY,chapter_row_id INTEGER,created_at INTEGER,chapter_page_id TEXT,page_order INTEGER,source_document_page_number INTEGER,page_type TEXT,page_title TEXT,introduction_english TEXT,introduction_hindi TEXT,explanation_english TEXT,explanation_hindi TEXT,key_points_english TEXT,key_points_hindi TEXT,examples_english TEXT,examples_hindi TEXT,exercises_json TEXT,summary_english TEXT,summary_hindi TEXT,raw_ocr_text TEXT,private_scan BLOB,private_path TEXT)");
                }
                @Override public void onUpgrade(@NonNull SupportSQLiteDatabase d,int oldVersion,int newVersion){}
            }).build());
        db=helper.getWritableDatabase();
        db.execSQL("INSERT INTO student_profiles VALUES(1,100),(2,200)");
        db.execSQL("INSERT INTO school_curriculum_profiles VALUES(1),(2)");
        db.execSQL("INSERT INTO school_subjects VALUES(10,1,101),(20,2,201)");
        db.execSQL("INSERT INTO school_books VALUES(11,10,102),(21,20,202)");
        db.execSQL("INSERT INTO school_book_chapters(chapter_row_id,book_row_id,created_at,chapter_id,chapter_title_hindi,private_scan,private_path) VALUES(12,11,103,'ch','गणित',X'AA','file:///storage/private.pdf'),(22,21,203,'ch','अन्य',X'BB','content://private')");
        db.execSQL("INSERT INTO school_book_chapter_contents(content_row_id,chapter_row_id,created_at,content_id,chapter_introduction_english,practice_questions_json,review_status,parent_approved) VALUES(13,12,104,'content','Introduction',?,'APPROVED',1),(23,22,204,'content','Other','[]','APPROVED',1)",
            new Object[]{"[{\"question\":\"प्रश्न\",\"private_path\":\"file:///storage/secret.pdf\"}]"});
        db.execSQL("INSERT INTO school_book_chapter_pages(chapter_page_row_id,chapter_row_id,created_at,chapter_page_id,page_order,source_document_page_number,raw_ocr_text,exercises_json,private_path) VALUES(14,12,105,'page',1,9,'विद्या ददाति विनयम्','[]','content://private'),(24,22,205,'page',1,7,'Other','[]','file:///private')");
    }
    @After public void close(){helper.close();}
    private boolean capture(long profile,long created,List<?> scopes){
        return DigitalStudyContentCapture.capture(db,profile,created,scopes,()->false,
            (table,key,parentTable,parentKey,fields)->{
                keys.add(table+":"+key+"->"+parentTable+":"+parentKey);
                rows.add(fields);return true;
            });
    }
    @Test public void exactStudentHierarchyAndDigitalFieldsOnly() throws Exception{
        assertTrue(capture(1,100,SCOPES));
        assertEquals(Arrays.asList("school_book_chapters:12:103->school_books:11:102",
            "school_book_chapter_contents:13:104->school_book_chapters:12:103",
            "school_book_chapter_pages:14:105->school_book_chapters:12:103"),keys);
        assertEquals("गणित",rows.get(0).get("chapter_title_hindi"));
        assertEquals("Introduction",rows.get(1).get("chapter_introduction_english"));
        JSONObject exercise=new JSONArray((String)rows.get(1).get("practice_questions_json")).getJSONObject(0);
        assertEquals("प्रश्न",exercise.getString("question"));assertFalse(exercise.has("private_path"));
        assertEquals("विद्या ददाति विनयम्",rows.get(2).get("raw_ocr_text"));
        assertEquals(1L,rows.get(2).get("page_order"));
        assertEquals(9L,rows.get(2).get("source_document_page_number"));
        for(Map<String,Object> row:rows){
            assertFalse(row.containsKey("private_scan"));assertFalse(row.containsKey("private_path"));
            assertFalse(row.containsKey("created_at"));assertFalse(row.containsKey("chapter_row_id"));
        }
        List<String> previous=new ArrayList<>(keys);
        db.execSQL("UPDATE school_book_chapter_pages SET raw_ocr_text='Updated' WHERE chapter_page_row_id=14");
        keys.clear();rows.clear();
        assertTrue(capture(1,100,SCOPES));assertEquals(previous,keys);
        assertEquals("Updated",rows.get(2).get("raw_ocr_text"));
    }
    @Test public void summaryRequiresParentAndReviewApprovalWithoutDeletingLocalData(){
        db.execSQL("UPDATE school_book_chapter_contents SET parent_approved=0 WHERE content_row_id=13");
        assertTrue(capture(1,100,SCOPES));assertEquals(2,keys.size());
        assertTrue(keys.stream().noneMatch(k->k.startsWith("school_book_chapter_contents")));
        keys.clear();rows.clear();
        db.execSQL("UPDATE school_book_chapter_contents SET parent_approved=1,review_status='DRAFT' WHERE content_row_id=13");
        assertTrue(capture(1,100,SCOPES));assertEquals(2,keys.size());
        keys.clear();rows.clear();
        db.execSQL("UPDATE school_book_chapter_contents SET review_status='APPROVED' WHERE content_row_id=13");
        assertTrue(capture(1,100,SCOPES));assertEquals(3,keys.size());
        assertFalse(rows.get(1).containsKey("parent_approved"));
        db.execSQL("UPDATE school_book_chapter_contents SET chapter_introduction_english='' WHERE content_row_id=13");
        keys.clear();rows.clear();
        assertTrue(capture(1,100,SCOPES));assertEquals(2,keys.size());
        try(android.database.Cursor c=db.query("SELECT count(*) FROM school_book_chapter_contents WHERE content_row_id=13")){
            assertTrue(c.moveToFirst());assertEquals(1,c.getInt(0));
        }
    }
    @Test public void missingScopeOrWrongCreationTimeEmitsNothing(){
        assertFalse(capture(1,100,Collections.singletonList("curriculum")));
        assertFalse(capture(1,100,Collections.singletonList("digital_content")));
        assertFalse(capture(1,200,SCOPES));
        assertTrue(rows.isEmpty());
    }
    @Test public void cancellationStopsCapture(){
        assertFalse(DigitalStudyContentCapture.capture(db,1,100,SCOPES,()->true,
            (table,key,parentTable,parentKey,fields)->{fail("Unexpected record");return true;}));
    }
    @Test public void largeMultilingualTextUsesLosslessChunks(){
        StringBuilder text=new StringBuilder();
        for(int i=0;i<22000;i++)text.append("गणित विद्या ");
        String value=text.toString();
        db.execSQL("UPDATE school_book_chapter_pages SET raw_ocr_text=? WHERE chapter_page_row_id=14",new Object[]{value});
        assertTrue(capture(1,100,SCOPES));
        String payload=new JSONObject(new TreeMap<>(rows.get(2))).toString();
        DigitalStudyTextChunks.Encoded encoded=DigitalStudyTextChunks.encode(payload);
        assertTrue(encoded.chunks.size()>1);
        assertEquals(payload,DigitalStudyTextChunks.decode(encoded.chunks,encoded.byteCount,encoded.sha256));
    }
    @Test(expected=IllegalArgumentException.class) public void privateReferenceInRawOcrRejected(){
        db.execSQL("UPDATE school_book_chapter_pages SET raw_ocr_text='See /storage/emulated/0/secret.pdf' WHERE chapter_page_row_id=14");
        capture(1,100,SCOPES);
    }
    @Test(expected=IllegalArgumentException.class) public void decodedJsonReferenceRejected(){
        DigitalStudyExerciseProjection.project("[{\"question\":\""+ "\\" +"u0063ontent://private/file\"}]");
    }
    @Test public void knownNestedEducationalStructurePreserved() throws Exception{
        String projected=DigitalStudyExerciseProjection.project("[{\"question\":\"Q\",\"options\":[\"एक\",\"Two\"],\"children\":[{\"text\":\"Subquestion\",\"image\":\"data:image/png;base64,AA\"}]}]");
        JSONObject item=new JSONArray(projected).getJSONObject(0);
        assertEquals("एक",item.getJSONArray("options").getString(0));
        assertFalse(item.getJSONArray("children").getJSONObject(0).has("image"));
    }
    @Test(expected=IllegalArgumentException.class) public void excessiveNestingRejected(){
        DigitalStudyExerciseProjection.project(String.join("",Collections.nCopies(30,"["))+"1"+String.join("",Collections.nCopies(30,"]")));
    }
    @Test(expected=IllegalArgumentException.class) public void unknownLegacyIdentityRejected(){
        db.execSQL("UPDATE school_book_chapter_pages SET created_at=0 WHERE chapter_page_row_id=14");
        capture(1,100,SCOPES);
    }
    @Test public void stageHierarchyDeduplicatesAndUsesOnlyKnownDeletion() throws Exception {
        // Complete the shared synthetic hierarchy schema for the bridge.
        for(String field:new String[]{"education_board","school_pattern","section","academic_session","study_medium"})
            db.execSQL("ALTER TABLE school_curriculum_profiles ADD COLUMN "+field+" TEXT NOT NULL DEFAULT 'demo'");
        for(String field:new String[]{"subject_id","subject_name_english","subject_name_hindi","subject_code","book_name","book_code","publisher_name"})
            db.execSQL("ALTER TABLE school_subjects ADD COLUMN "+field+" TEXT NOT NULL DEFAULT 'demo'");
        for(String field:new String[]{"book_id","book_title","book_subtitle","author_name","publisher_name","edition_name","publication_year","academic_session","class_name","education_board","study_medium","isbn_10","isbn_13","book_code","detected_cover_text"})
            db.execSQL("ALTER TABLE school_books ADD COLUMN "+field+" TEXT NOT NULL DEFAULT 'demo'");
        android.content.Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        java.io.File file=new java.io.File(context.getNoBackupFilesDir(),"outbox-bridge-"+UUID.randomUUID()+".db");
        String project="bridge-"+UUID.randomUUID(),owner="owner",link="11111111111111111111111111111111";
        DigitalStudyIdentityStore ids=new DigitalStudyIdentityStore(context);
        String student=ids.studentId(project+":"+owner,1,100);
        java.io.File consentDir=new java.io.File(context.getNoBackupFilesDir(),"bridge-consent-"+UUID.randomUUID());
        DigitalStudyExtendedConsentStore store=new DigitalStudyExtendedConsentStore(consentDir);
        DigitalStudyExtendedConsentStore.Binding binding=new DigitalStudyExtendedConsentStore.Binding(
                project,owner,"host",link,student,"recipient",1,100);
        try(DigitalStudyOutbox queue=new DigitalStudyOutbox(context,file)){
            DigitalStudyExtendedStaging denied=new DigitalStudyExtendedStaging(ids,queue,project,owner,link,student,"host",1,100,SCOPES,Collections.emptyList(),()->true);
            assertTrue(denied.stageHierarchy(db));assertEquals(0,queue.summary(project,owner,link).pending);
            DigitalStudyExtendedConsentStore.Receipt receipt=store.confirm(binding,SCOPES,SCOPES,1000);
            DigitalStudyExtendedStaging stage=DigitalStudyExtendedStaging.forReceipt(ids,queue,store,receipt,binding,SCOPES,()->true);
            assertTrue(stage.stageHierarchy(db));assertTrue(stage.stageHierarchy(db));
            assertEquals(6,queue.summary(project,owner,link).pending);
            String parent="";
            for(String table:Arrays.asList("school_curriculum_profiles","school_subjects","school_books","school_book_chapters","school_book_chapter_contents","school_book_chapter_pages")){
                DigitalStudyOutbox.Entry entry=queue.next(project,owner,link,Long.MAX_VALUE);
                assertNotNull(entry);assertEquals(table,entry.table);
                if(!table.equals("school_book_chapter_pages"))assertEquals(parent,entry.parentId);
                if(!table.equals("school_book_chapter_contents"))parent=entry.recordId;
                assertFalse(entry.row().containsKey("private_path"));
                if("school_book_chapter_contents".equals(entry.table)){
                    assertTrue(DigitalStudyContentCapture.currentApprovedSummary(db,ids,entry,1,100,()->false));
                    db.execSQL("UPDATE school_book_chapter_contents SET parent_approved=0 WHERE content_row_id=13");
                    assertFalse(DigitalStudyContentCapture.currentApprovedSummary(db,ids,entry,1,100,()->false));
                    db.execSQL("UPDATE school_book_chapter_contents SET parent_approved=1 WHERE content_row_id=13");
                    assertTrue(DigitalStudyContentCapture.currentApprovedSummary(db,ids,entry,1,100,()->false));
                }
                queue.acknowledge(entry,1);
            }
            assertNull(queue.next(project,owner,link,Long.MAX_VALUE));
            assertTrue(stage.stageHierarchy(db));assertEquals(0,queue.summary(project,owner,link).pending);
            db.beginTransaction();
            try{
                DigitalStudyContentDeletionJournal.record(db,"host","school_book_chapter_pages",14);
                db.execSQL("DELETE FROM school_book_chapter_pages WHERE chapter_page_row_id=14");
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
            assertTrue(stage.stageHierarchy(db));
            DigitalStudyOutbox.Entry deletion=queue.next(project,owner,link,Long.MAX_VALUE);
            assertNotNull(deletion);assertTrue(deletion.deleted);assertEquals("school_book_chapter_pages",deletion.table);
            assertEquals(1,deletion.expectedRevision);
            assertEquals(1,queue.summary(project,owner,link).pending);
            assertTrue(store.revoke(binding));
            assertFalse(stage.stageHierarchy(db));
            assertEquals(1,queue.summary(project,owner,link).pending);
        }finally{store.revoke(binding);consentDir.delete();android.database.sqlite.SQLiteDatabase.deleteDatabase(file);}
    }
    @Test public void extendedScopesRequireExplicitIntersectionAndParent(){
        assertEquals(Collections.singletonList("curriculum"),
                DigitalStudyExtendedStaging.allowedScopes(SCOPES,Collections.singletonList("curriculum")));
        assertTrue(DigitalStudyExtendedStaging.allowedScopes(SCOPES,Collections.singletonList("digital_content")).isEmpty());
        assertTrue(DigitalStudyExtendedStaging.allowedScopes(Arrays.asList("profile","progress"),SCOPES).isEmpty());
    }
}
