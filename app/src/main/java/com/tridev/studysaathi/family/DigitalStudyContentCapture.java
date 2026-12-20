package com.tridev.studysaathi.family;

import android.database.Cursor;
import androidx.sqlite.db.SupportSQLiteDatabase;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import org.json.JSONObject;

/**
 * Candidate digital-only chapter projection, not connected to the active worker.
 * Requires both granted curriculum and digital_content scopes; the caller must
 * also establish fresh explicit local opt-in and independently verify the grant.
 * Raw database row keys are internal mapping inputs, never remote metadata.
 */
final class DigitalStudyContentCapture {
    private DigitalStudyContentCapture() {}
    static final String CHAPTER = "school_book_chapters";
    static final String CONTENT = "school_book_chapter_contents";
    static final String PAGE = "school_book_chapter_pages";

    private static final String BOOK_TREE =
            " JOIN school_books b ON b.book_row_id=h.book_row_id" +
            " JOIN school_subjects t ON t.subject_row_id=b.subject_row_id" +
            " JOIN school_curriculum_profiles c ON c.profile_id=t.profile_id" +
            " JOIN student_profiles s ON s.profile_id=c.profile_id";
    private static final String EXACT_STUDENT = " WHERE s.profile_id=? AND s.created_at=?";
    static final String STUDENT_SQL = "SELECT 1 FROM student_profiles WHERE profile_id=? AND created_at=?";
    static final String CHAPTER_SQL =
            "SELECT b.book_row_id,b.created_at,h.chapter_row_id,h.created_at," +
            "h.chapter_id,h.chapter_number,h.chapter_title_english,h.chapter_title_hindi,h.chapter_subtitle," +
            "h.unit_name,h.chapter_description,h.learning_objectives,h.important_topics" +
            " FROM school_book_chapters h"+BOOK_TREE+EXACT_STUDENT+" ORDER BY b.book_row_id,h.chapter_row_id";
    // Same eligibility as SchoolBookChapterContentEntity.isReadyForChildMode.
    // Do not export parent_approved itself; only gate the local projection.
    static final String APPROVED_CONTENT =
            " AND d.parent_approved=1 AND d.review_status='APPROVED' AND ("+
            "length(d.chapter_introduction_english)>0 OR length(d.chapter_introduction_hindi)>0 OR "+
            "length(d.detailed_explanation_english)>0 OR length(d.detailed_explanation_hindi)>0 OR "+
            "length(d.chapter_summary_english)>0 OR length(d.chapter_summary_hindi)>0)";
    static final String CONTENT_SQL =
            "SELECT h.chapter_row_id,h.created_at,d.content_row_id,d.created_at," +
            "d.content_id,d.language_mode,d.chapter_introduction_english,d.chapter_introduction_hindi," +
            "d.detailed_explanation_english,d.detailed_explanation_hindi,d.key_points_english,d.key_points_hindi," +
            "d.important_terms_english,d.important_terms_hindi,d.worked_examples_english,d.worked_examples_hindi," +
            "d.real_life_examples_english,d.real_life_examples_hindi,d.common_mistakes_english,d.common_mistakes_hindi," +
            "d.chapter_summary_english,d.chapter_summary_hindi,d.practice_questions_json,d.content_source,d.review_status" +
            " FROM school_book_chapter_contents d JOIN school_book_chapters h ON h.chapter_row_id=d.chapter_row_id" +
            BOOK_TREE+EXACT_STUDENT+APPROVED_CONTENT+" ORDER BY h.chapter_row_id,d.content_row_id";
    static final String PAGE_SQL =
            "SELECT h.chapter_row_id,h.created_at,p.chapter_page_row_id,p.created_at," +
            "p.chapter_page_id,p.page_order,p.source_document_page_number,p.page_type,p.page_title," +
            "p.introduction_english,p.introduction_hindi,p.explanation_english,p.explanation_hindi," +
            "p.key_points_english,p.key_points_hindi,p.examples_english,p.examples_hindi,p.exercises_json," +
            "p.summary_english,p.summary_hindi,p.raw_ocr_text" +
            " FROM school_book_chapter_pages p JOIN school_book_chapters h ON h.chapter_row_id=p.chapter_row_id" +
            BOOK_TREE+EXACT_STUDENT+" ORDER BY h.chapter_row_id,p.page_order,p.chapter_page_row_id";

    static boolean capture(SupportSQLiteDatabase db,long profile,long created,List<?> scopes,
                           BooleanSupplier stopped,DigitalStudyCurriculumCapture.Sink sink) {
        if(profile<=0||created<=0||scopes==null||!scopes.contains("curriculum")
                ||!scopes.contains("digital_content")||stopped.getAsBoolean())return false;
        Object[] args={profile,created};
        db.beginTransactionNonExclusive();
        try {
            // Returning false for an absent identity must never infer a deletion.
            try(Cursor student=db.query(STUDENT_SQL,args)) {
                if(stopped.getAsBoolean()||!student.moveToFirst())return false;
            }
            if(!visit(db,CHAPTER_SQL,args,CHAPTER,DigitalStudyCurriculumCapture.BOOK,stopped,sink)
                    ||!visit(db,CONTENT_SQL,args,CONTENT,CHAPTER,stopped,sink)
                    ||!visit(db,PAGE_SQL,args,PAGE,CHAPTER,stopped,sink)
                    ||stopped.getAsBoolean()) return false;
            db.setTransactionSuccessful();
            return true;
        } finally {db.endTransaction();}
    }

    /** Candidate future online preflight. Older staged summary payloads are
     * never proof of current source approval. The current pilot never drains
     * these records. This method does not drop or acknowledge a queued row.
     * Caller must also fence consent, both accounts, grant, and device identity
     * and re-evaluate publication races before activating an extended worker. */
    static boolean currentApprovedSummary(SupportSQLiteDatabase db,DigitalStudyIdentityStore ids,
            DigitalStudyOutbox.Entry entry,long profile,long created,BooleanSupplier stopped){
        if(db==null||ids==null||entry==null||stopped==null||entry.deleted||!CONTENT.equals(entry.table)
                ||profile<=0||created<=0||stopped.getAsBoolean())return false;
        String namespace=entry.project+":"+entry.owner;
        if(!entry.student.equals(ids.knownStudentId(namespace,profile,created)))return false;
        final String expected;
        try{expected=new JSONObject(new TreeMap<>(entry.row())).toString();}
        catch(Exception invalid){return false;}
        final boolean[] found={false},matching={false};
        db.beginTransactionNonExclusive();
        try{
            visit(db,CONTENT_SQL,new Object[]{profile,created},CONTENT,CHAPTER,stopped,(table,key,parentTable,parentKey,fields)->{
                if(!entry.recordId.equals(ids.knownRecordId(namespace,entry.student,table,key)))return true;
                found[0]=true;
                matching[0]=entry.parentId.equals(ids.knownRecordId(namespace,entry.student,parentTable,parentKey))
                        &&expected.equals(new JSONObject(new TreeMap<>(fields)).toString());
                return false;
            });
            db.setTransactionSuccessful();
            return found[0]&&matching[0]&&!stopped.getAsBoolean();
        }catch(RuntimeException invalid){return false;}
        finally{db.endTransaction();}
    }

    private static boolean visit(SupportSQLiteDatabase db,String sql,Object[] args,String table,
                                 String parentTable,BooleanSupplier stopped,DigitalStudyCurriculumCapture.Sink sink) {
        try(Cursor row=db.query(sql,args)) {
            while(row.moveToNext()) {
                if(stopped.getAsBoolean())return false;
                String parent=DigitalStudyCurriculumCapture.rowKey(row.getLong(0),row.getLong(1));
                String key=DigitalStudyCurriculumCapture.rowKey(row.getLong(2),row.getLong(3));
                Map<String,Object> fields=new LinkedHashMap<>();
                for(int i=4;i<row.getColumnCount();i++) {
                    String column=row.getColumnName(i);
                    if(row.isNull(i))continue;
                    if(row.getType(i)==Cursor.FIELD_TYPE_INTEGER)fields.put(column,row.getLong(i));
                    else if(row.getType(i)==Cursor.FIELD_TYPE_STRING) {
                        String value=row.getString(i);
                        if("exercises_json".equals(column)||"practice_questions_json".equals(column))
                            value=DigitalStudyExerciseProjection.project(value);
                        else DigitalStudyExerciseProjection.requireDigitalText(value);
                        fields.put(column,value);
                    } else throw new IllegalArgumentException("Unexpected digital column type");
                }
                Map<String,Object> projected=DigitalStudyExportPolicy.project(table,fields);
                if(projected.isEmpty())throw new IllegalArgumentException("No approved content fields");
                // Validate exactly the serialized record size used by the existing
                // Outbox and its UTF-8 chunk transport. Never truncate text silently.
                DigitalStudyTextChunks.encode(new JSONObject(new TreeMap<>(projected)).toString());
                if(stopped.getAsBoolean()||!sink.put(table,key,parentTable,parent,projected))return false;
            }
        }
        return !stopped.getAsBoolean();
    }
}
