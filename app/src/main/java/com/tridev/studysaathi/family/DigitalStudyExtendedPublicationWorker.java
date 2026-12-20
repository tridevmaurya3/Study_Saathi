package com.tridev.studysaathi.family;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.work.*;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.firestore.*;
import com.tridev.studysaathi.data.local.database.StudySaathiDatabase;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** Candidate network WorkManager path. The single acceptance gate is closed.
 * Existing local staging and profile/progress network scheduler are preserved. */
public final class DigitalStudyExtendedPublicationWorker extends Worker {
    private static final Object LOCK=new Object();
    private static final int MAX_DRAIN=8;
    public DigitalStudyExtendedPublicationWorker(@NonNull Context c,@NonNull WorkerParameters p){super(c,p);}
    private static Constraints online(){return new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();}
    static void schedule(Context context,DigitalStudyExtendedConsentStore.Receipt receipt){
        if(!DigitalStudyPublicationPolicy.enabled())return;
        if(!DigitalStudyExtendedLocalSync.accountsMatch(context,receipt.binding))return;
        String key=DigitalStudySyncWorker.key(receipt.binding.project,receipt.binding.owner,receipt.binding.link);
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(key+"-extended-publish-periodic",ExistingPeriodicWorkPolicy.UPDATE,
                new PeriodicWorkRequest.Builder(DigitalStudyExtendedPublicationWorker.class,15,TimeUnit.MINUTES)
                        .setConstraints(online()).setInputData(DigitalStudyExtendedLocalSync.data(receipt)).addTag(key).addTag("digital-study-integration").build());
        kick(context,receipt);
    }
    static void kick(Context context,DigitalStudyExtendedConsentStore.Receipt receipt){
        if(!DigitalStudyPublicationPolicy.enabled())return;
        if(!DigitalStudyExtendedLocalSync.accountsMatch(context,receipt.binding))return;
        String key=DigitalStudySyncWorker.key(receipt.binding.project,receipt.binding.owner,receipt.binding.link);
        WorkManager.getInstance(context).enqueueUniqueWork(key+"-extended-publish-event",ExistingWorkPolicy.KEEP,
                new OneTimeWorkRequest.Builder(DigitalStudyExtendedPublicationWorker.class)
                        .setConstraints(online()).setInputData(DigitalStudyExtendedLocalSync.data(receipt)).addTag(key).addTag("digital-study-integration").build());
    }
    private static boolean confirmed(DocumentSnapshot d){return d!=null&&d.exists()&&!d.getMetadata().isFromCache()&&!d.getMetadata().hasPendingWrites();}
    @NonNull @Override public Result doWork(){
        if(!DigitalStudyPublicationPolicy.enabled()||isStopped()||!DigitalStudyIntegrationSession.configured())return Result.success();
        synchronized(LOCK){return execute();}
    }
    private Result execute(){
        Context c=getApplicationContext();
        try{
            DigitalStudyExtendedConsentStore store=new DigitalStudyExtendedConsentStore(c);
            DigitalStudyExtendedConsentStore.Binding b=DigitalStudyExtendedLocalSync.binding(getInputData());
            DigitalStudyExtendedConsentStore.Receipt receipt=store.read(b);
            if(receipt==null||!receipt.generation.equals(getInputData().getString("generation")))return Result.success();
            BooleanSupplier accounts=()->!isStopped()&&DigitalStudyPublicationPolicy.enabled()&&DigitalStudyExtendedLocalSync.accountsMatch(c,b);
            BooleanSupplier current=()->store.withCurrent(receipt,accounts,()->true);
            if(!current.getAsBoolean())return Result.success();
            DigitalStudyIdentityStore ids=new DigitalStudyIdentityStore(c);
            if(!b.student.equals(ids.knownStudentId(b.project+":"+b.owner,b.profile,b.created)))return Result.failure();
            FirebaseApp app=DigitalStudyIntegrationSession.open(c);
            FirebaseFirestore db=FirebaseFirestore.getInstance(app);
            DocumentSnapshot grant=Tasks.await(db.collection("digital_study_links_v1").document(b.link).get(Source.SERVER),20,TimeUnit.SECONDS);
            if(!confirmed(grant)||!"active".equals(grant.getString("status"))||!b.owner.equals(grant.getString("owner_uid"))
                    ||!b.student.equals(grant.getString("student_id"))||!b.recipient.equals(grant.getString("recipient_uid")))return Result.success();
            Object raw=grant.get("scopes");if(!(raw instanceof List)||!receipt.matchesServer(b,(List<?>)raw))return Result.success();
            List<?> scopes=Collections.unmodifiableList(new ArrayList<>((List<?>)raw));
            DocumentSnapshot pointer=Tasks.await(db.collection("digital_study_owners_v1").document(b.owner).collection("students").document(b.student)
                    .collection("access").document(b.recipient).get(Source.SERVER),20,TimeUnit.SECONDS);
            if(!confirmed(pointer)||!b.link.equals(pointer.getString("link_code"))||!current.getAsBoolean())return Result.success();
            SupportSQLiteDatabase source=StudySaathiDatabase.getInstance(c).getOpenHelper().getWritableDatabase();
            try(DigitalStudyOutbox queue=new DigitalStudyOutbox(c)){
                DigitalStudyOutboxRunner runner=new DigitalStudyOutboxRunner(app,queue);
                for(int n=0;n<MAX_DRAIN&&current.getAsBoolean();n++){
                    DigitalStudyOutboxRunner.Result result=runner.drainExtendedOne(receipt,scopes,source,ids,new com.tridev.studysaathi.data.exam.SmartExamResultStore(c),current);
                    if(result==DigitalStudyOutboxRunner.Result.ACCOUNT_UNAVAILABLE)return Result.success();
                    if(result==DigitalStudyOutboxRunner.Result.NOTHING_DUE)break;
                    if(result==DigitalStudyOutboxRunner.Result.RETRY_PENDING&&Thread.currentThread().isInterrupted())return Result.retry();
                }
                return current.getAsBoolean()&&queue.hasExtendedRetryableHead(b.project,b.owner,b.link,b.student,receipt.scopes,scopes)?Result.retry():Result.success();
            }
        }catch(InterruptedException e){Thread.currentThread().interrupt();return Result.retry();}
        catch(Exception e){
            Throwable cause=e instanceof java.util.concurrent.ExecutionException&&e.getCause()!=null?e.getCause():e;
            if(cause instanceof FirebaseFirestoreException){
                FirebaseFirestoreException.Code code=((FirebaseFirestoreException)cause).getCode();
                if(code==FirebaseFirestoreException.Code.PERMISSION_DENIED||code==FirebaseFirestoreException.Code.UNAUTHENTICATED)return Result.success();
            }
            return cause instanceof IllegalArgumentException||cause instanceof SecurityException||cause instanceof IllegalStateException?Result.failure():Result.retry();
        }
    }
}
