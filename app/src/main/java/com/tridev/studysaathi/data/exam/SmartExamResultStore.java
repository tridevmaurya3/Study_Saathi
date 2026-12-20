package com.tridev.studysaathi.data.exam;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;
import com.tridev.studysaathi.family.DigitalStudyQuizIdentity;
import com.tridev.studysaathi.family.DigitalStudyTextChunks;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;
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
    private static final Object LOCK=new Object();
    private final SharedPreferences prefs;
    private final File provenance;
    private final Supplier<String> currentHost;
    private Context eventContext;
    public SmartExamResultStore(Context context) {
        this(context.getApplicationContext().getSharedPreferences("study_saathi_smart_exam_results_v1", Context.MODE_PRIVATE),
                new File(context.getNoBackupFilesDir(),"digital_study_exam_provenance_v1"),DigitalStudyQuizIdentity::currentHostKey);
        eventContext=context.getApplicationContext();
    }
    SmartExamResultStore(SharedPreferences prefs,File provenance,Supplier<String> currentHost){
        this.prefs=prefs;this.provenance=provenance;this.currentHost=currentHost;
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
        long profile=session.resultProfileId,created=session.resultProfileCreatedAt;
        String key=prefix(profile,created)+session.resultId;
        String notifyHost=null;
        synchronized(LOCK){
            // Never attach new ownership to an existing or imported attempt.
            if(prefs.contains(key))return true;
            String raw=new JSONObject(result).toString();
            if(!prefs.edit().putString(key,raw).commit())return false;
            // Optional provenance is written only after the original summary has
            // durably succeeded. A crash in between safely leaves a local-only row.
            try{
                String host=currentHost.get();
                if(validHost(host)&&host.equals(session.resultHostKey)&&validAttempt(session.resultId)){
                    recordProvenance(key,host,raw);
                    if(owned(key,raw,host))notifyHost=host;
                }
            }catch(Exception ignored){/* Preserve the local saved result regardless. */}
        }
        // Do not hold the result-store lock while triggering WorkManager.
        if(eventContext!=null&&notifyHost!=null){
            try{com.tridev.studysaathi.family.DigitalStudyExtendedLocalSync.smartExamSaved(
                    eventContext,notifyHost,profile,created);}
            catch(RuntimeException ignored){/* persisted periodic scan is the fallback */}
        }
        return true;
    }

    private static boolean validHost(String value){return value!=null&&value.matches("[a-f0-9]{64}");}
    private static boolean validAttempt(String id){
        return id!=null&&id.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }
    private File evidence(String key){return new File(provenance,DigitalStudyTextChunks.digest(key)+".json");}
    private void recordProvenance(String key,String host,String raw) throws Exception{
        if(!provenance.isDirectory()&&!provenance.mkdirs())return;
        AtomicFile file=new AtomicFile(evidence(key));FileOutputStream out=null;
        // An existing sidecar may belong to an earlier row deleted/restored by
        // import. Never rebind this attempt ID to a new host or payload.
        if(evidence(key).exists()||new File(evidence(key).getPath()+".bak").exists()||
                new File(evidence(key).getPath()+".new").exists())return;
        try{
            out=file.startWrite();
            out.write(new JSONObject().put("version",1).put("key",DigitalStudyTextChunks.digest(key))
                    .put("host",host).put("sha256",DigitalStudyTextChunks.digest(raw)).toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(out);
        }catch(Exception e){if(out!=null)file.failWrite(out);throw e;}
    }
    private boolean owned(String key,String raw,String host){
        try{
            File f=evidence(key);if(f.length()>4096)return false;
            JSONObject j=new JSONObject(new String(new AtomicFile(f).readFully(),StandardCharsets.UTF_8));
            return j.getInt("version")==1&&host.equals(j.getString("host"))&&
                    DigitalStudyTextChunks.digest(key).equals(j.getString("key"))&&
                    DigitalStudyTextChunks.digest(raw).equals(j.getString("sha256"));
        }catch(Exception missingOrInvalid){return false;}
    }

    /** Exact, bounded lookup for a future queue preflight. No history scan, no
     * identity adoption, no fallback to an unverified local result. */
    public Map<String,Object> findOwned(long profile,long created,String host,String attempt){
        if(profile<=0||created<=0||!validHost(host)||!validAttempt(attempt))return Collections.emptyMap();
        String key=prefix(profile,created)+attempt;
        synchronized(LOCK){
            try{return ownedRow(key,prefs.getString(key,null),host,attempt);}
            catch(ClassCastException invalid){return Collections.emptyMap();}
        }
    }

    private Map<String,Object> ownedRow(String key,Object raw,String host,String attempt){
        if(!(raw instanceof String)||!owned(key,(String)raw,host))return Collections.emptyMap();
        try{
            JSONObject json=new JSONObject((String)raw);
            if(!attempt.equals(json.getString("attempt_id")))return Collections.emptyMap();
            Map<String,Object> row=new HashMap<>();
            java.util.Iterator<String> fields=json.keys();
            while(fields.hasNext()){String field=fields.next();row.put(field,json.get(field));}
            return Collections.unmodifiableMap(row);
        }catch(org.json.JSONException invalid){return Collections.emptyMap();}
    }

    public static final class OwnedPage {
        public final List<Map<String,Object>> rows;
        public final String after;
        public final boolean hasMore;
        private OwnedPage(List<Map<String,Object>> rows,String after,boolean more){
            this.rows=Collections.unmodifiableList(new ArrayList<>(rows));this.after=after;this.hasMore=more;
        }
    }

    /** Device-local provenance, never a server grant. Bounded, stable UUID
     * keyset for verified results only; legacy/imported records remain local.
     */
    public OwnedPage listOwned(long profile,long created,String host,String after,int limit){
        if(profile<=0||created<=0||!validHost(host)||after==null||(!after.isEmpty()&&!validAttempt(after))||limit<1||limit>100)
            throw new IllegalArgumentException("Invalid exam history request");
        synchronized(LOCK){
            String prefix=prefix(profile,created);
            Map<String,?> all=prefs.getAll();
            List<String> keys=new ArrayList<>();
            for(String key:all.keySet())if(key.startsWith(prefix)&&key.compareTo(prefix+after)>0&&validAttempt(key.substring(prefix.length())))keys.add(key);
            Collections.sort(keys);
            List<Map<String,Object>> rows=new ArrayList<>();
            String cursor=after;boolean more=false;
            for(String key:keys){
                String id=key.substring(prefix.length());
                Map<String,Object> row=ownedRow(key,all.get(key),host,id);
                if(row.isEmpty())continue;
                if(rows.size()==limit){more=true;break;}
                rows.add(row);cursor=id;
            }
            return new OwnedPage(rows,cursor,more);
        }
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
