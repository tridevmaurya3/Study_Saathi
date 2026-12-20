package com.tridev.studysaathi.family;

import android.database.Cursor;
import androidx.sqlite.db.SupportSQLiteDatabase;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Candidate bridge from approved local projections to the durable outbox.
 * Not a worker entry point. The caller must independently validate the server
 * grant, exact host/student binding and fresh category-specific consent.
 * A local staging decision does not authorize a network publication.
 */
final class DigitalStudyExtendedStaging {
    private final DigitalStudyIdentityStore ids;
    private final DigitalStudyOutbox queue;
    private final String project,owner,link,student,host,namespace;
    private final long profile,created;
    private final List<String> scopes;
    private final BooleanSupplier authorized;
    private interface Guard { boolean run(BooleanSupplier action); }
    private Guard guard = BooleanSupplier::getAsBoolean;
    private boolean interrupted;
    private long deferrals;

    DigitalStudyExtendedStaging(DigitalStudyIdentityStore ids,DigitalStudyOutbox queue,
            String project,String owner,String link,String student,String host,long profile,long created,
            List<?> serverScopes,List<?> consentScopes,BooleanSupplier authorized){
        if(project==null||project.isEmpty()||owner==null||owner.isEmpty()||host==null||host.isEmpty()
                ||!DigitalStudyPairingRepository.validId(link)||!DigitalStudyPairingRepository.validId(student)
                ||profile<=0||created<=0||authorized==null)throw new IllegalArgumentException("Invalid staging identity");
        this.ids=ids;this.queue=queue;this.project=project;this.owner=owner;this.link=link;
        this.student=student;this.host=host;this.profile=profile;this.created=created;
        this.namespace=project+":"+owner;this.authorized=authorized;
        this.scopes=allowedScopes(serverScopes,consentScopes);
    }

    /** Candidate receipt-bound bridge. The caller independently verifies the
     * exact current server grant/pointer before supplying verifiedScopes.
     * Every individual enqueue is fenced by the persisted receipt generation.
     */
    static DigitalStudyExtendedStaging forReceipt(DigitalStudyIdentityStore ids,DigitalStudyOutbox queue,
            DigitalStudyExtendedConsentStore store,DigitalStudyExtendedConsentStore.Receipt receipt,
            DigitalStudyExtendedConsentStore.Binding verifiedBinding,List<?> verifiedScopes,
            BooleanSupplier accountsStillMatch){
        if(receipt==null||!receipt.matchesServer(verifiedBinding,verifiedScopes))
            throw new IllegalArgumentException("Current verified grant and explicit consent required");
        DigitalStudyExtendedConsentStore.Binding b=receipt.binding;
        DigitalStudyExtendedStaging bridge=new DigitalStudyExtendedStaging(ids,queue,b.project,b.owner,b.link,
                b.student,b.host,b.profile,b.created,verifiedScopes,receipt.scopes,
                ()->store.withCurrent(receipt,accountsStillMatch,()->true));
        bridge.guard=action->store.withCurrent(receipt,accountsStillMatch,action);
        return bridge;
    }

    static List<String> allowedScopes(List<?> server,List<?> consent){
        return DigitalStudyPublicationPolicy.allowedScopes(server,consent);
    }

    private boolean stopped(){
        if(!authorized.getAsBoolean())interrupted=true;
        return interrupted;
    }

    private boolean validBinding(){
        return !stopped()&&student.equals(ids.knownStudentId(namespace,profile,created));
    }

    /** True means scan finished; deferred work is reported separately, not silently adopted. */
    boolean stageHierarchy(SupportSQLiteDatabase db){
        if(!validBinding())return false;
        if(!scopes.contains("curriculum"))return true;
        db.beginTransactionNonExclusive();
        try {
            // Only explicit evidence can establish a delete, even for a missing student.
            if(scopes.contains("digital_content")){
                DigitalStudyContentDeletionJournal.visitAbsent(db,host,profile,created,scopes,this::delete);
                if(interrupted||stopped())return false;
                if(!DigitalStudyApprovalWithdrawalJournal.visitWithdrawn(db,host,profile,created,scopes,this::withdraw))return false;
            }
            DigitalStudyCurriculumDeletionJournal.visitAbsent(db,host,profile,created,scopes,this::delete);
            if(interrupted||stopped())return false;
            boolean hasCurriculum;
            try(Cursor c=db.query(DigitalStudyCurriculumCapture.CURRICULUM_SQL,new Object[]{profile,created})){
                hasCurriculum=c.moveToFirst();
            }
            if(hasCurriculum){
                if(!DigitalStudyCurriculumCapture.capture(db,profile,created,scopes,this::stopped,this::upsert))return false;
                if(scopes.contains("digital_content")&&!DigitalStudyContentCapture.capture(db,profile,created,scopes,this::stopped,this::upsert))return false;
            }
            if(stopped())return false;
            db.setTransactionSuccessful();
            return true;
        }finally{db.endTransaction();}
    }

    /** Bounded initial/history scan. A deferred page must be retried from its original cursor. */
    DigitalStudyResultCapture.QuizPage stageQuizPage(SupportSQLiteDatabase db,long after,int limit){
        if(!validBinding()||!scopes.contains("quiz_results"))return null;
        long before=deferrals;
        DigitalStudyResultCapture.QuizPage page=DigitalStudyResultCapture.captureQuizPage(
                db,host,profile,created,scopes,after,limit,this::stopped,this::upsert);
        return deferrals!=before||interrupted?null:page;
    }

    DigitalStudyResultCapture.SmartPage stageSmartPage(SupportSQLiteDatabase db,
            com.tridev.studysaathi.data.exam.SmartExamResultStore store,String after,int limit){
        if(!validBinding()||!scopes.contains(DigitalStudyPublicationPolicy.SMART_EXAM))return null;
        long before=deferrals;
        DigitalStudyResultCapture.SmartPage page=DigitalStudyResultCapture.captureSmartPage(
                db,store,host,profile,created,scopes,after,limit,this::stopped,this::upsert);
        return deferrals!=before||interrupted?null:page;
    }

    boolean hasDeferred(){return deferrals>0;}

    private boolean validRow(String table,String key,String parentTable,String parentKey){
        if(stopped())return false;
        String scope=DigitalStudyPublicationPolicy.SMART_EXAM.equals(table)?DigitalStudyPublicationPolicy.SMART_EXAM:DigitalStudyExportPolicy.scopeFor(table);
        if(!scopes.contains(scope)||key==null||key.isEmpty()||parentKey==null||
                !DigitalStudyHierarchy.parentTable(table).equals(parentTable)||
                parentTable.isEmpty()!=parentKey.isEmpty()||
                (!parentTable.isEmpty()&&!scopes.contains(DigitalStudyExportPolicy.scopeFor(parentTable)))){
            interrupted=true;return false;
        }
        return true;
    }

    private boolean upsert(String table,String key,String parentTable,String parentKey,Map<String,Object> row){
        if(!validRow(table,key,parentTable,parentKey))return false;
        String parent=parentTable.isEmpty()?"":ids.knownRecordId(namespace,student,parentTable,parentKey);
        // A child must not manufacture a parent mapping that was never staged.
        if(parent==null){interrupted=true;return false;}
        String id=ids.recordId(namespace,student,table,key);
        if(stopped())return false;
        boolean current=guard.run(()->{
            if(DigitalStudyContentCapture.CONTENT.equals(table))
                queue.recoverApprovedSummary(project,owner,link,student,id,parent,row);
            long result=queue.capture(project,owner,link,student,id,parent,table,row);
            if(result==-2)deferrals++;
            return true;
        });
        if(!current)interrupted=true;
        return current;
    }

    private boolean withdraw(String table,String key,String parentTable,String parentKey){
        if(!DigitalStudyContentCapture.CONTENT.equals(table)||!validRow(table,key,parentTable,parentKey))return false;
        String id=ids.knownRecordId(namespace,student,table,key);
        if(id==null)return true;
        String parent=ids.knownRecordId(namespace,student,parentTable,parentKey);
        if(parent==null)return false;
        boolean current=guard.run(()->{
            if(queue.captureApprovalWithdrawal(project,owner,link,student,id,parent)==-2)deferrals++;
            return true;
        });
        if(!current)interrupted=true;
        return current;
    }

    private boolean delete(String table,String key,String parentTable,String parentKey){
        if(!validRow(table,key,parentTable,parentKey))return false;
        String id=ids.knownRecordId(namespace,student,table,key);
        if(id==null)return true; // Never manufacture an unknown tombstone.
        String parent=parentTable.isEmpty()?"":ids.knownRecordId(namespace,student,parentTable,parentKey);
        if(parent==null){interrupted=true;return false;}
        if(stopped())return false;
        boolean current=guard.run(()->{
            long result=queue.captureDeletion(project,owner,link,student,id,parent,table);
            if(result==-2)deferrals++;
            return true;
        });
        if(!current)interrupted=true;
        return current;
    }
}

