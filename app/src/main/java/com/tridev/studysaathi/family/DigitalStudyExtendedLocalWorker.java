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
            boolean moreHistory=false;
            synchronized(DigitalStudySyncWorker.CAPTURE_LOCK){
                // The stored verified scopes allow local staging only. They are
                // never used as proof that remote access still exists.
                try(DigitalStudyOutbox queue=new DigitalStudyOutbox(context)){
                    DigitalStudyExtendedStaging bridge=DigitalStudyExtendedStaging.forReceipt(
                            new DigitalStudyIdentityStore(context),queue,store,receipt,b,DigitalStudyPublicationPolicy.remoteScopes(receipt.scopes),
                            ()->!isStopped()&&DigitalStudyExtendedLocalSync.accountsMatch(context,b));
                    SupportSQLiteDatabase db=StudySaathiDatabase.getInstance(context).getOpenHelper().getWritableDatabase();
                    if(!bridge.stageHierarchy(db))return Result.success();
                    boolean quizAllowed=receipt.scopes.contains("quiz_results");
                    boolean smartAllowed=receipt.scopes.contains(DigitalStudyPublicationPolicy.SMART_EXAM);
                    long quizAfter=quizAllowed?store.quizCursor(receipt):0;
                    String smartAfter=smartAllowed?store.smartCursor(receipt):"";
                    java.util.function.BooleanSupplier accounts=()->!isStopped()&&DigitalStudyExtendedLocalSync.accountsMatch(context,b);
                    DigitalStudyHistoryPlan plan=DigitalStudyHistoryPlan.restore(getRunAttemptCount()>0,
                            quizAllowed,smartAllowed,quizAfter,smartAfter,store.pendingHistories(receipt,getId()));
                    int pending=plan.pending();
                    if(pending!=0&&!store.saveHistories(receipt,getId(),pending,accounts))
                        return store.withCurrent(receipt,accounts,()->true)?Result.retry():Result.success();
                    if(plan.quiz){
                        // Persist progress across bounded runs, then rescan from zero for updates.
                        long after=quizAfter;
                        for(int n=0;n<DigitalStudyHistoryPlan.PAGE_LIMIT&&!isStopped();n++){
                            DigitalStudyResultCapture.QuizPage page=bridge.stageQuizPage(db,after,100);
                            if(page==null)break; // A different link may own the head. Revisit on periodic capture.
                            if(page.hasMore&&page.afterAttempt<=after)throw new IllegalStateException("Quiz cursor did not advance");
                            if(!store.saveQuizCursor(receipt,page.hasMore?page.afterAttempt:0,
                                    ()->!isStopped()&&DigitalStudyExtendedLocalSync.accountsMatch(context,b))){moreHistory=true;break;}
                            if(!page.hasMore){
                                pending &= ~DigitalStudyHistoryPlan.QUIZ;
                                if(!store.saveHistories(receipt,getId(),pending,accounts))moreHistory=true;
                                break;
                            }
                            after=page.afterAttempt;
                            if(n+1==DigitalStudyHistoryPlan.PAGE_LIMIT)moreHistory=true;
                        }
                    }
                    if(plan.smart){
                        String after=smartAfter;
                        com.tridev.studysaathi.data.exam.SmartExamResultStore results=new com.tridev.studysaathi.data.exam.SmartExamResultStore(context);
                        for(int n=0;n<DigitalStudyHistoryPlan.PAGE_LIMIT&&!isStopped();n++){
                            DigitalStudyResultCapture.SmartPage page=bridge.stageSmartPage(db,results,after,100);
                            if(page==null)break; // A different link may own the head. Revisit on periodic capture.
                            if(page.hasMore&&page.after.compareTo(after)<=0)throw new IllegalStateException("Exam cursor did not advance");
                            if(!store.saveSmartCursor(receipt,page.hasMore?page.after:"",
                                    ()->!isStopped()&&DigitalStudyExtendedLocalSync.accountsMatch(context,b))){moreHistory=true;break;}
                            if(!page.hasMore){
                                pending &= ~DigitalStudyHistoryPlan.SMART;
                                if(!store.saveHistories(receipt,getId(),pending,accounts))moreHistory=true;
                                break;
                            }
                            after=page.after;
                            if(n+1==DigitalStudyHistoryPlan.PAGE_LIMIT)moreHistory=true; // continue bounded history at persisted cursor
                        }
                    }
                }
            }
            if(!isStopped())DigitalStudyExtendedPublicationWorker.kick(context,receipt);
            return moreHistory && store.withCurrent(receipt,
                    ()->!isStopped()&&DigitalStudyExtendedLocalSync.accountsMatch(context,b),()->true)
                    ? Result.retry() : Result.success();
        }catch(IllegalArgumentException|IllegalStateException invalid){return Result.failure();}
        catch(Exception temporary){return Result.retry();}
    }
}

