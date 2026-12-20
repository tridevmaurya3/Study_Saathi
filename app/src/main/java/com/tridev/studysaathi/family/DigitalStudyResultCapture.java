package com.tridev.studysaathi.family;

import android.database.Cursor;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.tridev.studysaathi.data.exam.SmartExamResultStore;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import org.json.JSONObject;

/** Candidate read-only result projection; not scheduled or connected to Firebase. */
final class DigitalStudyResultCapture {
    private DigitalStudyResultCapture() {}

    /** Internal local cursor, never a remote record ID. Null means no committed page. */
    static final class QuizPage {
        final long afterAttempt;
        final boolean hasMore;
        QuizPage(long afterAttempt,boolean hasMore){this.afterAttempt=afterAttempt;this.hasMore=hasMore;}
    }

    static final String QUIZ_SQL = "SELECT q.attempt_id,i.source_key,q.education_board,q.student_class,"+
            "q.subject_name,q.chapter_title,q.correct_answers,q.total_questions,q.percentage,q.attempted_at"+
            " FROM quiz_attempts q JOIN "+DigitalStudyQuizIdentity.TABLE+" i ON i.attempt_id=q.attempt_id"+
            " JOIN student_profiles s ON s.profile_id=q.profile_id AND s.profile_id=i.profile_id"+
            " AND s.created_at=i.profile_created WHERE i.host_key=? AND s.profile_id=? AND s.created_at=?"+
            " AND q.attempt_id>? ORDER BY q.attempt_id LIMIT ?";

    static QuizPage captureQuizPage(SupportSQLiteDatabase db,String host,long profile,long created,
                                    List<?> scopes,long after,int limit,BooleanSupplier stopped,
                                    DigitalStudyCurriculumCapture.Sink sink){
        if(host==null||host.isEmpty()||profile<=0||created<=0||after<0||limit<1||limit>100||
                scopes==null||!scopes.contains("quiz_results")||stopped.getAsBoolean())return null;
        db.beginTransactionNonExclusive();
        try {
            try(Cursor c=db.query(DigitalStudyContentCapture.STUDENT_SQL,new Object[]{profile,created})){
                if(!c.moveToFirst()||stopped.getAsBoolean())return null;
            }
            if(!DigitalStudyQuizIdentity.exists(db)){
                db.setTransactionSuccessful();
                return new QuizPage(after,false); // Legacy-only database is not an export source.
            }
            long last=after;
            int count=0;
            boolean more=false;
            try(Cursor row=db.query(QUIZ_SQL,new Object[]{DigitalStudyQuizIdentity.hostKey(host),profile,created,after,limit+1})){
                while(row.moveToNext()){
                    if(stopped.getAsBoolean())return null;
                    if(count==limit){more=true;break;}
                    String key=row.getString(1);
                    if(key==null||!key.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))
                        throw new IllegalArgumentException("Invalid quiz provenance identity");
                    Map<String,Object> fields=new LinkedHashMap<>();
                    for(int n=2;n<6;n++)fields.put(row.getColumnName(n),row.getString(n));
                    for(int n=6;n<10;n++)fields.put(row.getColumnName(n),row.getLong(n));
                    if(!sink.put("quiz_attempts",key,"","",projectQuiz(fields)))return null;
                    last=row.getLong(0);count++;
                }
            }
            if(stopped.getAsBoolean())return null;
            db.setTransactionSuccessful();
            return new QuizPage(last,more);
        }finally{db.endTransaction();}
    }

    static Map<String,Object> projectQuiz(Map<String,Object> fields){
        Map<String,Object> projected=DigitalStudyExportPolicy.project("quiz_attempts",fields);
        for(String label:new String[]{"education_board","student_class","subject_name","chapter_title"}){
            Object value=projected.get(label);
            if(!(value instanceof String))throw new IllegalArgumentException("Missing quiz label");
            DigitalStudyExerciseProjection.requireDigitalText((String)value);
        }
        long correct=number(projected,"correct_answers"),total=number(projected,"total_questions"),
                percentage=number(projected,"percentage"),attempted=number(projected,"attempted_at");
        if(total<=0||total>Integer.MAX_VALUE||correct>total||percentage>100||
                percentage!=Math.round(correct*100f/total)||attempted<=0)
            throw new IllegalArgumentException("Invalid quiz totals");
        DigitalStudyTextChunks.encode(new JSONObject(new TreeMap<>(projected)).toString());
        return projected;
    }

    static final class SmartPage {
        final String after;
        final boolean hasMore;
        SmartPage(String after,boolean hasMore){this.after=after;this.hasMore=hasMore;}
    }

    /** This candidate is NOT called by the quiz-only consent flow. An explicit
     * Smart Exam confirmation is additionally required before staging.
     */
    static SmartPage captureSmartPage(SupportSQLiteDatabase db,SmartExamResultStore store,String host,long profile,long created,
                                List<?> scopes,String after,int limit,BooleanSupplier stopped,DigitalStudyCurriculumCapture.Sink sink){
        if(host==null||host.isEmpty()||profile<=0||created<=0||scopes==null||!scopes.contains(DigitalStudyPublicationPolicy.SMART_EXAM)||stopped.getAsBoolean())return null;
        db.beginTransactionNonExclusive();
        try {
            try(Cursor c=db.query(DigitalStudyContentCapture.STUDENT_SQL,new Object[]{profile,created})){
                if(!c.moveToFirst()||stopped.getAsBoolean())return null;
            }
            SmartExamResultStore.OwnedPage page=store.listOwned(profile,created,DigitalStudyQuizIdentity.hostKey(host),after,limit);
            for(Map<String,Object> row:page.rows){
                if(stopped.getAsBoolean())return null;
                Map<String,Object> projected=projectSmart(row);
                if(!sink.put("smart_exam_results",(String)projected.get("attempt_id"),"","",projected))return null;
            }
            if(stopped.getAsBoolean())return null;
            db.setTransactionSuccessful();
            return new SmartPage(page.after,page.hasMore);
        }finally{db.endTransaction();}
    }

    /** Candidate exact-source fence. A future publication caller must additionally
     * verify current server grant/pointer and an explicit Smart Exam consent
     * generation. This method does not itself authorize remote publication. */
    static boolean currentOwnedSmartExam(SupportSQLiteDatabase db,SmartExamResultStore store,DigitalStudyIdentityStore ids,
            DigitalStudyOutbox.Entry entry,String host,long profile,long created,
            BooleanSupplier smartConsentCurrent,BooleanSupplier stopped){
        if(db==null||store==null||ids==null||entry==null||host==null||host.isEmpty()||profile<=0||created<=0
                ||entry.deleted||!"smart_exam_results".equals(entry.table)||!entry.parentId.isEmpty()
                ||smartConsentCurrent==null||stopped==null||stopped.getAsBoolean()||!smartConsentCurrent.getAsBoolean())return false;
        String namespace=entry.project+":"+entry.owner;
        if(!entry.student.equals(ids.knownStudentId(namespace,profile,created)))return false;
        try{
            Map<String,Object> queued=entry.row();
            Object attempt=queued.get("attempt_id");
            if(!(attempt instanceof String)||!entry.recordId.equals(ids.knownRecordId(namespace,entry.student,
                    "smart_exam_results",(String)attempt)))return false;
            db.beginTransactionNonExclusive();
            try{
                try(Cursor c=db.query(DigitalStudyContentCapture.STUDENT_SQL,new Object[]{profile,created})){
                    if(!c.moveToFirst())return false;
                }
                Map<String,Object> owned=store.findOwned(profile,created,DigitalStudyQuizIdentity.hostKey(host),(String)attempt);
                boolean valid=!owned.isEmpty()&&sameSmartPayload(queued,owned)&&!stopped.getAsBoolean()&&smartConsentCurrent.getAsBoolean();
                db.setTransactionSuccessful();
                return valid;
            }finally{db.endTransaction();}
        }catch(Exception invalid){return false;}
    }

    static boolean sameSmartPayload(Map<String,Object> queued,Map<String,Object> source){
        try{
            if(queued==null||source==null||queued.isEmpty()||source.isEmpty())return false;
            Map<String,Object> projected=projectSmart(source);
            // A queued record must already be a canonical allowlisted payload.
            return DigitalStudySmartExamFence.same(queued,projected);
        }catch(RuntimeException invalid){return false;}
    }

    static Map<String,Object> projectSmart(Map<String,Object> row){
        Map<String,Object> projected=DigitalStudyExportPolicy.project("smart_exam_results",row);
        Object id=projected.get("attempt_id");
        if(!(id instanceof String)||!((String)id).matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"))
            throw new IllegalArgumentException("Invalid attempt identity");
        for(String label:new String[]{"subject_name","chapter_title"}){
            Object value=projected.get(label);
            if(!(value instanceof String))throw new IllegalArgumentException("Missing result label");
            DigitalStudyExerciseProjection.requireDigitalText((String)value);
        }
        long questions=number(projected,"total_questions"),correct=number(projected,"correct_answers"),
                wrong=number(projected,"wrong_answers"),skipped=number(projected,"skipped_answers"),
                pending=number(projected,"pending_review");
        long total=number(projected,"total_marks"),earned=number(projected,"earned_marks"),
                percent=number(projected,"score_percent"),duration=number(projected,"duration_seconds"),
                elapsed=number(projected,"elapsed_seconds"),submitted=number(projected,"submitted_at");
        if(questions<=0||questions>Integer.MAX_VALUE||correct>questions||wrong>questions||skipped>questions||
                pending>questions||correct+wrong+skipped+pending!=questions||
                total<=0||total>Integer.MAX_VALUE||earned>total||percent>100||
                percent!=Math.round(100f*earned/total)||duration<=0||elapsed>duration||submitted<=0)
            throw new IllegalArgumentException("Invalid exam totals");
        DigitalStudyTextChunks.encode(new JSONObject(new TreeMap<>(projected)).toString());
        return projected;
    }

    private static long number(Map<String,Object> row,String key){
        Object value=row.get(key);
        if(!(value instanceof Integer)&&!(value instanceof Long))throw new IllegalArgumentException("Missing integer: "+key);
        long n=((Number)value).longValue();
        if(n<0)throw new IllegalArgumentException("Negative result field: "+key);
        return n;
    }
}
