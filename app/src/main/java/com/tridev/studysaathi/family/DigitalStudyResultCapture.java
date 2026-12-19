package com.tridev.studysaathi.family;

import android.database.Cursor;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.tridev.studysaathi.data.exam.SmartExamResultStore;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import org.json.JSONObject;

/** Candidate read-only result projection; not scheduled or connected to Firebase. */
final class DigitalStudyResultCapture {
    private DigitalStudyResultCapture() {}

    static boolean captureSmart(SupportSQLiteDatabase db,SmartExamResultStore store,long profile,long created,
                                List<?> scopes,BooleanSupplier stopped,DigitalStudyCurriculumCapture.Sink sink){
        if(profile<=0||created<=0||scopes==null||!scopes.contains("quiz_results")||stopped.getAsBoolean())return false;
        db.beginTransactionNonExclusive();
        try {
            try(Cursor c=db.query(DigitalStudyContentCapture.STUDENT_SQL,new Object[]{profile,created})){
                if(!c.moveToFirst()||stopped.getAsBoolean())return false;
            }
            for(Map<String,Object> row:store.list(profile,created)){
                if(stopped.getAsBoolean())return false;
                Map<String,Object> projected=projectSmart(row);
                if(!sink.put("smart_exam_results",(String)projected.get("attempt_id"),"","",projected))return false;
            }
            if(stopped.getAsBoolean())return false;
            db.setTransactionSuccessful();
            return true;
        }finally{db.endTransaction();}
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
