package com.tridev.studysaathi.data.exam;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Persist submitted exam summaries once per stable attempt and original student identity.
 * Existing quiz records and private written answers are not copied or modified.
 */
public final class SmartExamResultStore {
    private final SharedPreferences prefs;
    public SmartExamResultStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences("study_saathi_smart_exam_results_v1", Context.MODE_PRIVATE);
    }
    private static String prefix(long profile, long created) { return profile + ":" + created + ":"; }

    public static Map<String, Object> summary(ExamRules.Session s) {
        if (s==null || !s.submitted || s.resultId==null || s.resultId.isEmpty()
                || s.resultProfileId<=0 || s.resultProfileCreatedAt<=0 || s.resultSubmittedWallTime<=0
                || s.total()<=0) return Collections.emptyMap();
        Map<String,Object> result=new HashMap<>();
        result.put("attempt_id",s.resultId); result.put("subject_name",s.subject); result.put("chapter_title",s.chapter);
        result.put("total_questions",s.questions.size()); result.put("correct_answers",s.correctCount());
        result.put("wrong_answers",s.questions.size()-s.correctCount()-s.skipped()-s.pendingCount());
        result.put("skipped_answers",s.skipped()); result.put("pending_review",s.pendingCount());
        result.put("earned_marks",s.earned()); result.put("total_marks",s.total());
        result.put("score_percent",Math.round(100f*s.earned()/s.total()));
        result.put("duration_seconds",s.durationSeconds);
        result.put("elapsed_seconds",Math.max(0L,s.durationSeconds-s.remaining(s.submittedAt)));
        result.put("submitted_at",s.resultSubmittedWallTime);
        return Collections.unmodifiableMap(result);
    }

    public boolean save(ExamRules.Session session) {
        Map<String,Object> result=summary(session);
        if(result.isEmpty())return false;
        String key=prefix(session.resultProfileId,session.resultProfileCreatedAt)+session.resultId;
        if(prefs.contains(key))return true;
        return prefs.edit().putString(key,new JSONObject(result).toString()).commit();
    }

    public List<Map<String,Object>> list(long profileId,long profileCreatedAt) {
        if(profileId<=0||profileCreatedAt<=0)return Collections.emptyList();
        String prefix=prefix(profileId,profileCreatedAt);
        List<Map<String,Object>> results=new ArrayList<>();
        for(Map.Entry<String,?> entry:prefs.getAll().entrySet()){
            if(!entry.getKey().startsWith(prefix)||!(entry.getValue() instanceof String))continue;
            try {
                JSONObject json=new JSONObject((String)entry.getValue());
                Map<String,Object> row=new HashMap<>();
                java.util.Iterator<String> keys=json.keys();
                while(keys.hasNext()){String k=keys.next();row.put(k,json.get(k));}
                // The stored key must bind the payload to its original attempt.
                Object id=row.get("attempt_id");
                if(!(id instanceof String)||!entry.getKey().equals(prefix+id))continue;
                results.add(Collections.unmodifiableMap(row));
            } catch(org.json.JSONException ignored) { /* Preserve malformed local record; do not export it. */ }
        }
        return results;
    }
}
