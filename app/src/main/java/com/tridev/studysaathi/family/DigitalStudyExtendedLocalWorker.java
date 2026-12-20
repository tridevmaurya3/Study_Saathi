package com.tridev.studysaathi.family;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import com.tridev.studysaathi.data.local.database.StudySaathiDatabase;

/** Debug-only local staging: no Firestore calls, no publication. */
public final class DigitalStudyExtendedLocalWorker extends Worker {
    public DigitalStudyExtendedLocalWorker(@NonNull Context context,@NonNull WorkerParameters params){super(context,params);}
    @NonNull @Override public Result doWork(){
        if(isStopped()||!DigitalStudyIntegrationSession.configured())return Result.success();
        Context context=getApplicationContext();
        try{
            DigitalStudyExtendedConsentStore store=new DigitalStudyExtendedConsentStore(context);
            DigitalStudyExtendedConsentStore.Binding b=DigitalStudyExtendedLocalSync.binding(getInputData());
            DigitalStudyExtendedConsentStore.Receipt receipt=store.read(b);
            if(receipt==null||!receipt.generation.equals(getInputData().getString("generation"))
                    ||!DigitalStudyExtendedLocalSync.accountsMatch(context,b))return Result.success();
            synchronized(DigitalStudySyncWorker.CAPTURE_LOCK){
                // The stored verified scopes allow local staging only. They are
                // never used as proof that remote access still exists.
                try(DigitalStudyOutbox queue=new DigitalStudyOutbox(context)){
                    DigitalStudyExtendedStaging bridge=DigitalStudyExtendedStaging.forReceipt(
                            new DigitalStudyIdentityStore(context),queue,store,receipt,b,receipt.scopes,
                            ()->!isStopped()&&DigitalStudyExtendedLocalSync.accountsMatch(context,b));
                    SupportSQLiteDatabase db=StudySaathiDatabase.getInstance(context).getOpenHelper().getWritableDatabase();
                    if(!bridge.stageHierarchy(db))return Result.success();
                    if(receipt.scopes.contains("quiz_results")){
                        // Persist progress across bounded runs, then rescan from zero for updates.
                        long after=store.quizCursor(receipt);
                        for(int n=0;n<10&&!isStopped();n++){
                            DigitalStudyResultCapture.QuizPage page=bridge.stageQuizPage(db,after,100);
                            if(page==null)break;
                            if(page.hasMore&&page.afterAttempt<=after)throw new IllegalStateException("Quiz cursor did not advance");
                            if(!store.saveQuizCursor(receipt,page.hasMore?page.afterAttempt:0,
                                    ()->!isStopped()&&DigitalStudyExtendedLocalSync.accountsMatch(context,b)))break;
                            if(!page.hasMore)break;
                            after=page.afterAttempt;
                        }
                    }
                }
            }
            if(!isStopped())DigitalStudyExtendedPublicationWorker.kick(context,receipt);
            return Result.success();
        }catch(IllegalArgumentException|IllegalStateException invalid){return Result.failure();}
        catch(Exception temporary){return Result.retry();}
    }
}

