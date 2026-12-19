package com.tridev.studysaathi.family;

import android.os.Looper;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestoreException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Explicit single-operation drain for a configured, verified integration account.
 * No default app, background activation, UI or production configuration is introduced.
 * Caller must schedule due work on a background worker and display blocked errors.
 */
public final class DigitalStudyOutboxRunner {
    private static final Object DRAIN_LOCK=new Object();
    public enum Result { NOTHING_DUE, SENT, RETRY_PENDING, BLOCKED, ACCOUNT_UNAVAILABLE }
    private final FirebaseApp app;
    private final DigitalStudyOutbox outbox;
    public DigitalStudyOutboxRunner(FirebaseApp integrationApp,DigitalStudyOutbox outbox){
        if(integrationApp==null || FirebaseApp.DEFAULT_APP_NAME.equals(integrationApp.getName())
                || integrationApp.getOptions().getProjectId()==null)
            throw new IllegalArgumentException("Explicit named integration Firebase app required");
        this.app=integrationApp;this.outbox=outbox;
    }
    Result drainPilotOne(String expectedOwner,String grantCode,String student,boolean profile,boolean progress) {
        if(Looper.myLooper()==Looper.getMainLooper())throw new IllegalStateException("Background worker required");
        if(expectedOwner==null||!DigitalStudyPairingRepository.validId(grantCode))throw new IllegalArgumentException("Grant required");
        synchronized(DRAIN_LOCK){
            FirebaseUser user=FirebaseAuth.getInstance(app).getCurrentUser();
            if(user==null||!user.isEmailVerified()||!expectedOwner.equals(user.getUid()))return Result.ACCOUNT_UNAVAILABLE;
            DigitalStudyOutbox.Entry entry=outbox.nextPilot(app.getOptions().getProjectId(),expectedOwner,grantCode,student,profile,progress,System.currentTimeMillis());
            if(entry==null)return Result.NOTHING_DUE;
            try{
                long revision=Tasks.await(new DigitalStudyRecordRepository(app).publishQueued(entry.owner,entry.link,
                        entry.student,entry.recordId,entry.parentId,entry.table,entry.row(),entry.expectedRevision,entry.deleted),60,TimeUnit.SECONDS);
                outbox.acknowledge(entry,revision);return Result.SENT;
            }catch(InterruptedException e){
                Thread.currentThread().interrupt();return Result.RETRY_PENDING;
            }catch(Exception e){
                Throwable cause=e instanceof ExecutionException&&e.getCause()!=null?e.getCause():e;
                boolean retryable=cause instanceof TimeoutException;
                if(cause instanceof FirebaseFirestoreException){
                    FirebaseFirestoreException.Code code=((FirebaseFirestoreException)cause).getCode();
                    retryable=code==FirebaseFirestoreException.Code.UNAVAILABLE||code==FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
                            ||code==FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED;
                }
                outbox.failed(entry,retryable,System.currentTimeMillis());
                return retryable&&entry.failures+1<DigitalStudyRetry.MAX_FAILURES?Result.RETRY_PENDING:Result.BLOCKED;
            }
        }
    }
}
