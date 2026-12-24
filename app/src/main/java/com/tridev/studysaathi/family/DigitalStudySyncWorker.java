package com.tridev.studysaathi.family;

import android.content.Context;
import android.database.Cursor;
import androidx.annotation.NonNull;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.work.*;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.*;
import com.tridev.studysaathi.data.local.database.StudySaathiDatabase;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** Explicit opt-in debug sync for verified student profile and learning progress.
 * Every execution revalidates both accounts, current server grant and exact local student.
 */
public final class DigitalStudySyncWorker extends Worker {
    private static final Object LOCK=new Object();
    static final Object CAPTURE_LOCK=new Object();
    private static final int MAX_DRAIN=8;
    public DigitalStudySyncWorker(@NonNull Context context,@NonNull WorkerParameters params){super(context,params);}
    static String key(String project,String owner,String link){return "digital-study-"+DigitalStudyTextChunks.digest(project+":"+owner+":"+link);}
    public static void schedule(Context context,FirebaseApp app,String owner,String defaultUid,String link,long profile,long created){
        if(!DigitalStudyIntegrationSession.configured()||!DigitalStudyPairingRepository.validId(link)||owner==null||defaultUid==null||profile<=0||created<=0)
            throw new IllegalArgumentException("Approved student and integration identity required");
        String project=app.getOptions().getProjectId();String key=key(project,owner,link);
        Data data=new Data.Builder().putString("project",project).putString("owner",owner).putString("default_uid",defaultUid)
                .putString("link",link).putLong("profile",profile).putLong("created",created).build();
        DigitalStudyChangeSync.enable(context,key,data);
        Constraints constraints=new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
        WorkManager wm=WorkManager.getInstance(context);
        wm.enqueueUniquePeriodicWork(key,ExistingPeriodicWorkPolicy.UPDATE,new PeriodicWorkRequest.Builder(DigitalStudySyncWorker.class,15,TimeUnit.MINUTES)
                .setInputData(data).setConstraints(constraints).addTag(key).addTag("digital-study-integration").build());
        wm.enqueueUniqueWork(key+"-now",ExistingWorkPolicy.KEEP,new OneTimeWorkRequest.Builder(DigitalStudySyncWorker.class)
                .setInputData(data).setConstraints(constraints).addTag(key).addTag("digital-study-integration").build());
    }
    public static void stop(Context c,String project,String owner,String link){String key=key(project,owner,link);DigitalStudyChangeSync.disable(c,key);new DigitalStudyExtendedConsentStore(c).revoke(project,owner,link);WorkManager.getInstance(c).cancelAllWorkByTag(key);}
    public static void stopAll(Context c){DigitalStudyChangeSync.disableAll(c);new DigitalStudyExtendedConsentStore(c).revokeAll();WorkManager.getInstance(c).cancelAllWorkByTag("digital-study-integration");if(com.tridev.studysaathi.SmartMappingTransport.ENABLED)SmartMappingSyncWorker.stopAll(c);}
    private boolean matches(FirebaseAuth auth,String uid){FirebaseUser u=auth.getCurrentUser();return uid!=null&&u!=null&&uid.equals(u.getUid());}
    @NonNull @Override public Result doWork(){
        synchronized(LOCK){return execute();}
    }
    private Result execute(){
        String project=getInputData().getString("project"),owner=getInputData().getString("owner"),defaultUid=getInputData().getString("default_uid"),link=getInputData().getString("link");
        long profile=getInputData().getLong("profile",-1),created=getInputData().getLong("created",-1);
        if(isStopped()||!DigitalStudyIntegrationSession.configured()||project==null||owner==null||!DigitalStudyPairingRepository.validId(link)||profile<=0||created<=0)return Result.failure();
        Context context=getApplicationContext();
        if(!matches(FirebaseAuth.getInstance(),defaultUid))return Result.failure();
        try{
            FirebaseApp app=DigitalStudyIntegrationSession.open(context);FirebaseAuth auth=FirebaseAuth.getInstance(app);
            if(!project.equals(app.getOptions().getProjectId())||!matches(auth,owner)||!DigitalStudyIntegrationSession.verified(auth))return Result.failure();
            FirebaseFirestore db=FirebaseFirestore.getInstance(app);
            DocumentSnapshot grant=Tasks.await(db.collection("digital_study_links_v1").document(link).get(Source.SERVER),20,TimeUnit.SECONDS);
            if(!owner.equals(grant.getString("owner_uid"))){DigitalStudyChangeSync.forgetVerified(context,getInputData());return Result.failure();}
            try(DigitalStudyOutbox queue=new DigitalStudyOutbox(context)){
                if("revoked".equals(grant.getString("status"))){stop(context,project,owner,link);queue.discardGrant(project,owner,link);return Result.success();}
                String student=new DigitalStudyIdentityStore(context).studentId(DigitalStudyReleaseFixture.namespace(project,owner,DigitalStudyIntegrationSession.releaseTestBuild()),profile,created);
                if(!"active".equals(grant.getString("status"))||!student.equals(grant.getString("student_id"))){DigitalStudyChangeSync.forgetVerified(context,getInputData());return Result.failure();}
                Object raw=grant.get("scopes");if(!(raw instanceof List)){DigitalStudyChangeSync.forgetVerified(context,getInputData());return Result.failure();}
                List<?> scopes=(List<?>)raw;String recipient=grant.getString("recipient_uid");
                if(recipient==null||recipient.isEmpty()||(recipient.equals(owner)&&!DigitalStudyPairingPanel.sameAccountGrant(grant,auth.getCurrentUser(),FirebaseAuth.getInstance().getCurrentUser()))||recipient.contains("/")){DigitalStudyChangeSync.forgetVerified(context,getInputData());return Result.failure();}
                DocumentSnapshot pointer=Tasks.await(db.collection("digital_study_owners_v1").document(owner).collection("students").document(student).collection("access").document(recipient).get(Source.SERVER),20,TimeUnit.SECONDS);
                if(!link.equals(pointer.getString("link_code"))){DigitalStudyChangeSync.forgetVerified(context,getInputData());return Result.failure();}
                if(isStopped()||!matches(auth,owner)||!matches(FirebaseAuth.getInstance(),defaultUid))return Result.failure();
                // The existing explicit Start dialog permits only profile/progress, even
                // when the approved pairing grant contains more categories.
                boolean pilotProfile=scopes.contains("profile"),pilotProgress=scopes.contains("progress");
                List<String> pilotScopes=DigitalStudyChangeSync.verifiedScopes(pilotProfile,pilotProgress);
                DigitalStudyChangeSync.rememberVerified(context,getInputData(),student,pilotScopes);
                if(pilotScopes.isEmpty())return Result.success();
                synchronized(CAPTURE_LOCK){
                    if(!capture(context,project,owner,defaultUid,student,profile,created,pilotScopes,
                            () -> isStopped()||!matches(auth,owner)||!matches(FirebaseAuth.getInstance(),defaultUid),
                            (record,table,row) -> {if(row==null)queue.captureDeletion(project,owner,link,student,record,table);else queue.capture(project,owner,link,student,record,"",table,row);return true;}))return Result.failure();
                }
                DigitalStudyOutboxRunner runner=new DigitalStudyOutboxRunner(app,queue);
                for(int i=0;i<MAX_DRAIN&&!isStopped();i++){
                    if(!matches(auth,owner)||!matches(FirebaseAuth.getInstance(),defaultUid))return Result.failure();
                    DigitalStudyOutboxRunner.Result result=runner.drainPilotOne(owner,link,student,pilotProfile,pilotProgress);
                    if(result==DigitalStudyOutboxRunner.Result.NOTHING_DUE)return queue.hasPilotRetryableHead(project,owner,link,student,pilotProfile,pilotProgress)?Result.retry():Result.success();
                    if(result==DigitalStudyOutboxRunner.Result.RETRY_PENDING&&Thread.currentThread().isInterrupted())return Result.retry();
                    if(result==DigitalStudyOutboxRunner.Result.ACCOUNT_UNAVAILABLE)return Result.failure();
                    // A blocked record does not prevent independent permitted records from draining.
                }
                return !isStopped() && queue.hasPilotRetryableHead(project,owner,link,student,pilotProfile,pilotProgress)
                        ? Result.retry() : Result.success();
            }
        }catch(InterruptedException e){Thread.currentThread().interrupt();return Result.retry();}
        catch(Exception e){
            Throwable cause=e instanceof java.util.concurrent.ExecutionException&&e.getCause()!=null?e.getCause():e;
            if(cause instanceof FirebaseFirestoreException){
                FirebaseFirestoreException.Code c=((FirebaseFirestoreException)cause).getCode();
                if(c==FirebaseFirestoreException.Code.PERMISSION_DENIED||c==FirebaseFirestoreException.Code.UNAUTHENTICATED){DigitalStudyChangeSync.forgetVerified(context,getInputData());return Result.failure();}
            }
            return cause instanceof IllegalArgumentException||cause instanceof IllegalStateException?Result.failure():Result.retry();
        }
    }
    interface SnapshotSink { boolean put(String record,String table,Map<String,Object> row); }
    /** Query only known digital columns for the still-existing local identity; no scan path or BLOB is selected. */
    static boolean capture(Context c,String project,String owner,String host,String student,long profile,long created,List<?> scopes,BooleanSupplier stopped,SnapshotSink sink){
        SupportSQLiteDatabase db=StudySaathiDatabase.getInstance(c).getOpenHelper().getReadableDatabase();
        Object[] args={profile,created};DigitalStudyIdentityStore ids=new DigitalStudyIdentityStore(c);
        String namespace=DigitalStudyReleaseFixture.namespace(project,owner,DigitalStudyIntegrationSession.releaseTestBuild());
        if(DigitalStudyIntegrationSession.releaseTestBuild()){
            // Require an explicitly created synthetic profile, but export constants only.
            try(Cursor candidate=db.query("SELECT student_name FROM student_profiles WHERE profile_id=? AND created_at=?",args)){
                if(stopped.getAsBoolean()||!candidate.moveToFirst()||!DigitalStudyReleaseFixture.STUDENT.equals(candidate.getString(0)))return false;
            }
            for(String table:new String[]{"student_profiles","lesson_progress"}){
                if(stopped.getAsBoolean())return false;
                if(scopes.contains(DigitalStudyExportPolicy.scopeFor(table))&&
                    !sink.put(ids.recordId(namespace,student,table,"release-fixture"),table,DigitalStudyReleaseFixture.row(table)))return false;
            }
            return !stopped.getAsBoolean();
        }
        Map<String,Object> profileRow=null;
        try(Cursor row=db.query("SELECT student_name,education_board,student_class,study_medium,explanation_language,is_active FROM student_profiles WHERE profile_id=? AND created_at=?",args)){
            if(stopped.getAsBoolean())return false;
            if(row.moveToFirst())profileRow=map(row,null);
        }
        if(profileRow==null){
            // Never infer deletion from an empty result after a restore, error, or identity mismatch.
            return DigitalStudyDeletionJournal.visitAbsent(db,host,profile,created,(table,source)->{
                if(stopped.getAsBoolean())return false;
                if(!"student_profiles".equals(table)&&!"lesson_progress".equals(table))return true;
                if(!scopes.contains(DigitalStudyExportPolicy.scopeFor(table)))return true;
                String record=ids.knownRecordId(namespace,student,table,source);
                return record==null||sink.put(record,table,null);
            });
        }
        DigitalStudyDeletionJournal.clearIfRestored(db,host,profile,created);
        if(scopes.contains("profile")){
            String record=ids.recordId(namespace,student,"student_profiles","profile");
            if(!sink.put(record,"student_profiles",profileRow))return false;
        }
        if(scopes.contains("progress")){
            try(Cursor row=db.query("SELECT p.progress_key,p.education_board,p.student_class,p.subject_name,p.chapter_title,p.progress_percent,p.is_completed,p.last_studied_at,p.completed_at FROM lesson_progress p JOIN student_profiles s ON s.profile_id=p.profile_id WHERE s.profile_id=? AND s.created_at=? ORDER BY p.progress_key",args)){
                while(row.moveToNext()&&!stopped.getAsBoolean()){
                    String source=row.getString(0);if(source==null||source.isEmpty())continue;
                    String record=ids.recordId(namespace,student,"lesson_progress",source);
                    if(!sink.put(record,"lesson_progress",map(row,"progress_key")))return false;
                }
            }
        }
        return !stopped.getAsBoolean();
    }
    private static Map<String,Object> map(Cursor cursor,String excluded){
        Map<String,Object> row=new HashMap<>();
        for(int i=0;i<cursor.getColumnCount();i++){
            String column=cursor.getColumnName(i);if(column.equals(excluded)||cursor.isNull(i))continue;
            switch(cursor.getType(i)){
                case Cursor.FIELD_TYPE_INTEGER:row.put(column,cursor.getLong(i));break;
                case Cursor.FIELD_TYPE_FLOAT:row.put(column,cursor.getDouble(i));break;
                case Cursor.FIELD_TYPE_STRING:row.put(column,cursor.getString(i));break;
                default:break;
            }
        }
        return row;
    }
}

