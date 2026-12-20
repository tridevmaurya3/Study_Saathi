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
    /** Candidate extended drain shares the pilot drain lock but never selects pilot rows.
     * Local approval failure blocks only that immutable operation; do not discard
     * old records or fabricate a replacement revision. */
    Result drainExtendedOne(DigitalStudyExtendedConsentStore.Receipt receipt,java.util.List<?> serverScopes,
            androidx.sqlite.db.SupportSQLiteDatabase source,DigitalStudyIdentityStore ids,
            com.tridev.studysaathi.data.exam.SmartExamResultStore exams,
            java.util.function.BooleanSupplier current){
        if(Looper.myLooper()==Looper.getMainLooper())throw new IllegalStateException("Background worker required");
        if(!DigitalStudyPublicationPolicy.enabled()||receipt==null||current==null||!current.getAsBoolean())return Result.ACCOUNT_UNAVAILABLE;
        DigitalStudyExtendedConsentStore.Binding b=receipt.binding;
        if(!b.project.equals(app.getOptions().getProjectId())||!receipt.matchesServer(b,serverScopes))return Result.ACCOUNT_UNAVAILABLE;
        synchronized(DRAIN_LOCK){
            FirebaseUser u=FirebaseAuth.getInstance(app).getCurrentUser();
            if(u==null||!u.isEmailVerified()||!b.owner.equals(u.getUid())||!current.getAsBoolean())return Result.ACCOUNT_UNAVAILABLE;
            DigitalStudyOutbox.Entry e=outbox.nextExtended(b.project,b.owner,b.link,b.student,receipt.scopes,serverScopes,System.currentTimeMillis());
            if(e==null)return Result.NOTHING_DUE;
            if(!DigitalStudyPublicationPolicy.sameIdentity(e.project,e.owner,e.link,e.student,b.project,b.owner,b.link,b.student)
                    ||!DigitalStudyPublicationPolicy.permits(e.table,receipt.scopes,serverScopes))return Result.ACCOUNT_UNAVAILABLE;
            boolean smart=DigitalStudyPublicationPolicy.SMART_EXAM.equals(e.table);
            boolean summary=!e.deleted&&DigitalStudyContentCapture.CONTENT.equals(e.table);
            java.util.function.BooleanSupplier stillApproved=()->current.getAsBoolean()&&(e.deleted||sourceStudentExists(source,b.profile,b.created))&&(!smart||DigitalStudyResultCapture.currentOwnedSmartExam(source,exams,ids,e,b.host,b.profile,b.created,
                    ()->current.getAsBoolean()&&receipt.scopes.contains(DigitalStudyPublicationPolicy.SMART_EXAM),()->!current.getAsBoolean()))&&(!summary||
                    DigitalStudyContentCapture.currentApprovedSummary(source,ids,e,b.profile,b.created,()->!current.getAsBoolean()));
            if(!stillApproved.getAsBoolean()){
                if(!current.getAsBoolean())return Result.ACCOUNT_UNAVAILABLE;
                if(summary)outbox.blockUnapprovedSummary(e);
                else outbox.failed(e,false,System.currentTimeMillis());
                return Result.BLOCKED;
            }
            try{
                long revision=Tasks.await(new DigitalStudyRecordRepository(app).publishExtendedQueued(
                        b.owner,b.link,b.student,b.recipient,e.recordId,e.parentId,e.table,e.row(),e.expectedRevision,e.deleted,
                        receipt.scopes,stillApproved),60,TimeUnit.SECONDS);
                // A confirmed committed operation is acknowledged even if local consent
                // changed during the in-flight request: no phantom duplicate revision.
                outbox.acknowledge(e,revision);return Result.SENT;
            }catch(InterruptedException interrupted){Thread.currentThread().interrupt();return Result.RETRY_PENDING;}
            catch(Exception failure){
                if(!current.getAsBoolean())return Result.ACCOUNT_UNAVAILABLE;
                Throwable cause=failure instanceof ExecutionException&&failure.getCause()!=null?failure.getCause():failure;
                boolean retryable=cause instanceof TimeoutException;
                if(cause instanceof FirebaseFirestoreException){
                    FirebaseFirestoreException.Code code=((FirebaseFirestoreException)cause).getCode();
                    if(code==FirebaseFirestoreException.Code.PERMISSION_DENIED||code==FirebaseFirestoreException.Code.UNAUTHENTICATED)return Result.ACCOUNT_UNAVAILABLE;
                    retryable=code==FirebaseFirestoreException.Code.UNAVAILABLE||code==FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
                            ||code==FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED;
                }
                outbox.failed(e,retryable,System.currentTimeMillis());
                return retryable&&e.failures+1<DigitalStudyRetry.MAX_FAILURES?Result.RETRY_PENDING:Result.BLOCKED;
            }
        }
    }

    private static boolean sourceStudentExists(androidx.sqlite.db.SupportSQLiteDatabase source,long profile,long created){
        try(android.database.Cursor c=source.query(DigitalStudyContentCapture.STUDENT_SQL,new Object[]{profile,created})){return c.moveToFirst();}
        catch(RuntimeException unavailable){return false;}
    }

}

