package com.tridev.studysaathi.family;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class DigitalStudyOutboxTest {
    private static final String PROJECT="demo-digital-study-pairing",OWNER="owner",OTHER="other";
    private static final String LINK="11111111111111111111111111111111", STUDENT="22222222222222222222222222222222",
            RECORD="33333333333333333333333333333333", OTHER_RECORD="44444444444444444444444444444444";
    private Context context;private File file;private DigitalStudyOutbox queue;
    @Before public void setup(){
        context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        file=new File(context.getNoBackupFilesDir(),"outbox-test-"+java.util.UUID.randomUUID()+".db");
        queue=new DigitalStudyOutbox(context,file);
    }
    @After public void cleanup(){queue.close();SQLiteDatabase.deleteDatabase(file);}
    private long add(String owner,String record,String name,long revision){
        Map<String,Object> row=new HashMap<>();row.put("student_name",name);row.put("scan_blob",new byte[]{1,2,3});row.put("file_path","/storage/private");
        return queue.enqueue(PROJECT,owner,LINK,STUDENT,record,"","student_profiles",row,false,revision);
    }
    private DigitalStudyOutbox.Entry next(){return queue.next(PROJECT,OWNER,LINK,Long.MAX_VALUE);}
    @Test public void survivesReopenAndAcknowledgesOnlyOldOperation() throws Exception {
        long first=add(OWNER,RECORD,"A",0);
        assertEquals(first,add(OWNER,RECORD,"A",0));
        DigitalStudyOutbox.Entry sent=next();assertEquals(first,sent.seq);
        assertEquals(1,sent.row().size());assertEquals("A",sent.row().get("student_name"));
        long second=add(OWNER,RECORD,"B",0);
        queue.close();queue=new DigitalStudyOutbox(context,file);
        assertEquals(first,next().seq);
        queue.acknowledge(sent,1);
        assertEquals(second,next().seq);assertEquals(1,next().expectedRevision);
        assertEquals("B",next().row().get("student_name"));
        queue.acknowledge(sent,1);assertEquals(second,next().seq);
        queue.acknowledge(next(),2);assertNull(next());
    }
    @Test public void blockedRecordDoesNotBlockOtherRecordsOrLeakAcrossAccounts(){
        add(OWNER,RECORD,"A",0);add(OWNER,RECORD,"B",0);add(OWNER,OTHER_RECORD,"C",0);
        add(OTHER,RECORD,"D",0);
        queue.failed(next(),false,100);
        assertEquals(OTHER_RECORD,next().recordId);
        assertEquals(OTHER,queue.next(PROJECT,OTHER,LINK,Long.MAX_VALUE).owner);
        assertNull(queue.next("another-project",OWNER,LINK,Long.MAX_VALUE));
        assertEquals(3,queue.discardGrant(PROJECT,OWNER,LINK));assertNull(next());
        assertNotNull(queue.next(PROJECT,OTHER,LINK,Long.MAX_VALUE));
    }
    @Test public void retryWaitsAndKeepsSnapshot(){
        long seq=add(OWNER,RECORD,"A",0);
        queue.failed(next(),true,100);
        assertNull(queue.next(PROJECT,OWNER,LINK,10099));
        assertEquals(seq,queue.next(PROJECT,OWNER,LINK,10100).seq);
        assertEquals(1,next().failures);
    }
    @Test public void captureDeduplicatesAcknowledgedSnapshotAndUsesRevision(){
        Map<String,Object> row=new HashMap<>();row.put("student_name","A");
        queue.capture(PROJECT,OWNER,LINK,STUDENT,RECORD,"","student_profiles",row);
        assertEquals(1,queue.summary(PROJECT,OWNER,LINK).pending);
        queue.acknowledge(next(),1);
        assertEquals(0,queue.summary(PROJECT,OWNER,LINK).pending);
        assertTrue(queue.summary(PROJECT,OWNER,LINK).lastSent>0);
        assertEquals(0,queue.summary(PROJECT,OTHER,LINK).lastSent);
        assertEquals(-1,queue.capture(PROJECT,OWNER,LINK,STUDENT,RECORD,"","student_profiles",row));
        row.put("student_name","B");
        queue.capture(PROJECT,OWNER,LINK,STUDENT,RECORD,"","student_profiles",row);
        assertEquals(1,next().expectedRevision);
        queue.failed(next(),false,100);
        assertEquals(1,queue.summary(PROJECT,OWNER,LINK).blocked);
    }
    @Test public void backoffKeepsRetryableHeadButBlockedChainDoesNotRetry(){
        add(OWNER,RECORD,"A",0);
        queue.failed(next(),true,100);
        assertNull(queue.next(PROJECT,OWNER,LINK,101));
        assertTrue(queue.hasRetryableHead(PROJECT,OWNER,LINK));
        queue.failed(next(),false,10100);
        add(OWNER,RECORD,"B",0);
        assertFalse(queue.hasRetryableHead(PROJECT,OWNER,LINK));
        add(OWNER,OTHER_RECORD,"C",0);
        assertTrue(queue.hasRetryableHead(PROJECT,OWNER,LINK));
        assertFalse(queue.hasRetryableHead("different",OWNER,LINK));
    }

    @Test public void otherGrantDoesNotReplacePendingCanonicalSnapshot() throws Exception {
        String otherLink="55555555555555555555555555555555";
        add(OWNER,RECORD,"A",0);
        Map<String,Object> changed=new HashMap<>();changed.put("student_name","B");
        assertEquals(-2,queue.capture(PROJECT,OWNER,otherLink,STUDENT,RECORD,"","student_profiles",changed));
        assertEquals("A",next().row().get("student_name"));
        assertEquals(0,queue.summary(PROJECT,OWNER,otherLink).pending);
        assertTrue(queue.capture(PROJECT,OWNER,otherLink,STUDENT,OTHER_RECORD,"","student_profiles",changed)>0);
        queue.acknowledge(next(),1);
        assertTrue(queue.capture(PROJECT,OWNER,otherLink,STUDENT,RECORD,"","student_profiles",changed)>0);
        assertEquals(2,queue.summary(PROJECT,OWNER,otherLink).pending);
    }

    @Test public void offlineSnapshotsRetainOrderThroughReopen() throws Exception {
        Map<String,Object> row=new HashMap<>();row.put("student_name","A");
        queue.capture(PROJECT,OWNER,LINK,STUDENT,RECORD,"","student_profiles",row);
        row.put("student_name","B");
        queue.capture(PROJECT,OWNER,LINK,STUDENT,RECORD,"","student_profiles",row);
        queue.close();queue=new DigitalStudyOutbox(context,file);
        assertEquals("A",next().row().get("student_name"));
        queue.acknowledge(next(),1);
        assertEquals("B",next().row().get("student_name"));
        assertEquals(1,next().expectedRevision);
    }
    @Test public void tombstonesRequireKnownRevisionOrPendingPredecessor(){
        assertEquals(-1,queue.captureDeletion(PROJECT,OWNER,LINK,STUDENT,RECORD,"student_profiles"));
        add(OWNER,RECORD,"A",0);
        long deletion=queue.captureDeletion(PROJECT,OWNER,LINK,STUDENT,RECORD,"student_profiles");
        assertTrue(deletion>0);
        assertEquals(deletion,queue.captureDeletion(PROJECT,OWNER,LINK,STUDENT,RECORD,"student_profiles"));
        assertFalse(next().deleted);
        queue.acknowledge(next(),1);
        assertEquals(deletion,next().seq);
        assertTrue(next().deleted);
        assertEquals(1,next().expectedRevision);
        queue.acknowledge(next(),2);
        assertEquals(-1,queue.captureDeletion(PROJECT,OWNER,LINK,STUDENT,RECORD,"student_profiles"));
        assertNull(next());
    }

    @Test public void acknowledgedDeleteCanBeFollowedByExplicitRestoredSnapshot(){
        add(OWNER,RECORD,"A",0);
        queue.acknowledge(next(),1);
        queue.captureDeletion(PROJECT,OWNER,LINK,STUDENT,RECORD,"student_profiles");
        queue.acknowledge(next(),2);
        Map<String,Object> row=new HashMap<>();row.put("student_name","A");
        queue.capture(PROJECT,OWNER,LINK,STUDENT,RECORD,"","student_profiles",row);
        assertFalse(next().deleted);
        assertEquals(2,next().expectedRevision);
    }

    @Test public void tombstoneCannotReassignAnotherGrantsPendingRecord(){
        add(OWNER,RECORD,"A",0);
        String otherLink="55555555555555555555555555555555";
        assertEquals(-2,queue.captureDeletion(PROJECT,OWNER,otherLink,STUDENT,RECORD,"student_profiles"));
        assertEquals(0,queue.summary(PROJECT,OWNER,otherLink).pending);
        assertEquals(-1,queue.captureDeletion(PROJECT,OTHER,LINK,STUDENT,RECORD,"student_profiles"));
    }

    private static final String PARENT="66666666666666666666666666666666";
    private static final String WRONG_PARENT="77777777777777777777777777777777";
    private Map<String,Object> bookRow(String title) {
        Map<String,Object> row=new HashMap<>();row.put("book_title",title);return row;
    }

    private static final String ROOT="88888888888888888888888888888888";
    private void enqueueParents() {
        queue.capture(PROJECT,OWNER,LINK,STUDENT,ROOT,"","school_curriculum_profiles",
            java.util.Collections.singletonMap("education_board","CBSE"));
        queue.capture(PROJECT,OWNER,LINK,STUDENT,PARENT,ROOT,"school_subjects",
            java.util.Collections.singletonMap("subject_name_english","Math"));
    }
    private void acknowledgeParents() {
        enqueueParents();
        assertEquals(ROOT,next().recordId);queue.acknowledge(next(),1);
        assertEquals(PARENT,next().recordId);queue.acknowledge(next(),1);
    }

    @Test public void childQueuedBeforeParentsWaitsUntilBothAreAcknowledged() {
        queue.capture(PROJECT,OWNER,LINK,STUDENT,RECORD,PARENT,"school_books",bookRow("Math"));
        assertNull(next());assertFalse(queue.hasRetryableHead(PROJECT,OWNER,LINK));
        acknowledgeParents();
        assertEquals(RECORD,next().recordId);
    }

    @Test public void blockedParentUpdateHoldsChildButNotIndependentRecord() {
        acknowledgeParents();
        queue.capture(PROJECT,OWNER,LINK,STUDENT,PARENT,ROOT,"school_subjects",
            java.util.Collections.singletonMap("subject_name_english","Updated"));
        queue.capture(PROJECT,OWNER,LINK,STUDENT,RECORD,PARENT,"school_books",bookRow("Math"));
        assertEquals(PARENT,next().recordId);queue.failed(next(),false,100);
        assertNull(next());assertFalse(queue.hasRetryableHead(PROJECT,OWNER,LINK));
        add(OWNER,OTHER_RECORD,"Independent",0);
        assertEquals(OTHER_RECORD,next().recordId);
    }

    @Test public void wrongTypeReceiptCannotAuthorizeBook() {
        queue.capture(PROJECT,OWNER,LINK,STUDENT,PARENT,"","student_profiles",
            java.util.Collections.singletonMap("student_name","Wrong parent type"));
        queue.acknowledge(next(),1);
        queue.capture(PROJECT,OWNER,LINK,STUDENT,RECORD,PARENT,"school_books",bookRow("Math"));
        assertNull(next());
        assertFalse(queue.hasRetryableHead(PROJECT,OWNER,LINK));
    }

    @Test public void parentDeletionWaitsForLiveChildAndLaterChildTombstone() {
        acknowledgeParents();
        queue.capture(PROJECT,OWNER,LINK,STUDENT,RECORD,PARENT,"school_books",bookRow("Math"));
        queue.acknowledge(next(),1);
        queue.captureDeletion(PROJECT,OWNER,LINK,STUDENT,ROOT,"school_curriculum_profiles");
        queue.captureDeletion(PROJECT,OWNER,LINK,STUDENT,PARENT,ROOT,"school_subjects");
        assertNull(next());assertFalse(queue.hasRetryableHead(PROJECT,OWNER,LINK));
        queue.captureDeletion(PROJECT,OWNER,LINK,STUDENT,RECORD,PARENT,"school_books");
        assertEquals(RECORD,next().recordId);queue.acknowledge(next(),2);
        assertEquals(PARENT,next().recordId);queue.acknowledge(next(),2);
        assertEquals(ROOT,next().recordId);queue.acknowledge(next(),2);
        assertNull(next());
    }

    @Test public void parentRetryWindowDoesNotCauseChildToBypassIt() {
        enqueueParents();
        queue.capture(PROJECT,OWNER,LINK,STUDENT,RECORD,PARENT,"school_books",bookRow("Math"));
        queue.failed(next(),true,100);
        assertNull(queue.next(PROJECT,OWNER,LINK,101));
        assertTrue(queue.hasRetryableHead(PROJECT,OWNER,LINK));
        assertEquals(ROOT,queue.next(PROJECT,OWNER,LINK,10100).recordId);
    }

    @Test public void childTombstonePreservesParentAndRevisionAcrossRestart() throws Exception {
        acknowledgeParents();
        queue.capture(PROJECT,OWNER,LINK,STUDENT,RECORD,PARENT,"school_books",bookRow("Math"));
        long tombstone=queue.captureDeletion(PROJECT,OWNER,LINK,STUDENT,RECORD,PARENT,"school_books");
        assertEquals(tombstone,queue.captureDeletion(PROJECT,OWNER,LINK,STUDENT,RECORD,PARENT,"school_books"));
        assertEquals(PARENT,next().parentId);
        queue.acknowledge(next(),1);
        queue.close();queue=new DigitalStudyOutbox(context,file);
        assertEquals(tombstone,next().seq);
        assertEquals(PARENT,next().parentId);
        assertEquals(1,next().expectedRevision);
        assertTrue(next().deleted);
        queue.acknowledge(next(),2);
        assertEquals(-1,queue.captureDeletion(PROJECT,OWNER,LINK,STUDENT,RECORD,PARENT,"school_books"));
        queue.capture(PROJECT,OWNER,LINK,STUDENT,RECORD,PARENT,"school_books",bookRow("Math"));
        assertEquals(2,next().expectedRevision);assertFalse(next().deleted);
    }

    @Test public void wrongParentCannotDeduplicateOrTombstoneAcknowledgedChild() {
        acknowledgeParents();
        queue.capture(PROJECT,OWNER,LINK,STUDENT,RECORD,PARENT,"school_books",bookRow("Math"));
        queue.acknowledge(next(),1);
        assertEquals(-1,queue.capture(PROJECT,OWNER,LINK,STUDENT,RECORD,PARENT,"school_books",bookRow("Math")));
        try {
            queue.capture(PROJECT,OWNER,LINK,STUDENT,RECORD,WRONG_PARENT,"school_books",bookRow("Math"));
            fail("Same payload must not mask a parent conflict");
        } catch (IllegalStateException expected) {}
        try {
            queue.captureDeletion(PROJECT,OWNER,LINK,STUDENT,RECORD,WRONG_PARENT,"school_books");
            fail("Wrong parent must not be allowed to delete a record");
        } catch (IllegalStateException expected) {}
        assertNull(next());
        assertTrue(queue.captureDeletion(PROJECT,OWNER,LINK,STUDENT,RECORD,PARENT,"school_books")>0);
        assertEquals(PARENT,next().parentId);
    }

    @Test public void acknowledgedParentCannotBeReplacedWithAnotherRecordType() {
        acknowledgeParents();
        queue.capture(PROJECT,OWNER,LINK,STUDENT,RECORD,PARENT,"school_books",bookRow("Math"));
        queue.acknowledge(next(),1);
        try {
            queue.captureDeletion(PROJECT,OWNER,LINK,STUDENT,RECORD,PARENT,"school_subjects");
            fail("Table mapping must be immutable");
        } catch (IllegalStateException expected) {}
        assertNull(next());
    }

    @Test public void childRequiresParentAndRootCannotHaveOne() {
        try {
            queue.capture(PROJECT,OWNER,LINK,STUDENT,RECORD,"","school_books",bookRow("Math"));
            fail("Missing book parent");
        } catch (IllegalArgumentException expected) {}
        try {
            queue.capture(PROJECT,OWNER,LINK,STUDENT,RECORD,PARENT,"student_profiles",
                java.util.Collections.singletonMap("student_name","A"));
            fail("Unexpected root parent");
        } catch (IllegalArgumentException expected) {}
        assertNull(next());
    }

    private void createLegacy(int version) {
        queue.close();
        try(SQLiteDatabase db=SQLiteDatabase.openOrCreateDatabase(file,null)) {
            db.execSQL("CREATE TABLE digital_outbox (seq INTEGER PRIMARY KEY AUTOINCREMENT, project TEXT NOT NULL, owner TEXT NOT NULL, link TEXT NOT NULL, student TEXT NOT NULL, record_id TEXT NOT NULL, parent_id TEXT NOT NULL, table_name TEXT NOT NULL, payload TEXT NOT NULL, deleted INTEGER NOT NULL, expected INTEGER NOT NULL, failures INTEGER NOT NULL DEFAULT 0, retry_at INTEGER NOT NULL DEFAULT 0, blocked INTEGER NOT NULL DEFAULT 0)");
            db.execSQL("CREATE INDEX digital_outbox_record ON digital_outbox(project,owner,student,record_id,seq)");
            db.execSQL("INSERT INTO digital_outbox(project,owner,link,student,record_id,parent_id,table_name,payload,deleted,expected,failures,retry_at,blocked) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
                new Object[]{PROJECT,OWNER,LINK,STUDENT,OTHER_RECORD,"","student_profiles","{\"student_name\":\"Queued\"}",0,0,1,123,0});
            if(version==2) {
                db.execSQL("CREATE TABLE digital_receipts (project TEXT NOT NULL, owner TEXT NOT NULL, student TEXT NOT NULL, record_id TEXT NOT NULL, link TEXT NOT NULL, revision INTEGER NOT NULL, hash TEXT NOT NULL, sent_at INTEGER NOT NULL, PRIMARY KEY(project,owner,student,record_id))");
                db.execSQL("INSERT INTO digital_receipts VALUES(?,?,?,?,?,?,?,?)",
                    new Object[]{PROJECT,OWNER,STUDENT,RECORD,LINK,7,
                        DigitalStudyTextChunks.digest("{\"student_name\":\"Old\"}"),99});
            }
            db.setVersion(version);
        }
        queue=new DigitalStudyOutbox(context,file);
    }

    @Test public void migrationFromV1PreservesQueuedPayloadAndBackoff() throws Exception {
        createLegacy(1);
        assertNull(queue.next(PROJECT,OWNER,LINK,122));
        assertEquals("Queued",next().row().get("student_name"));
        assertEquals(1,next().failures);
        queue.acknowledge(next(),1);
        assertEquals(0,queue.summary(PROJECT,OWNER,LINK).pending);
    }

    @Test public void migrationFromV2KeepsLegacyRootReceiptButDoesNotInventHierarchy() throws Exception {
        createLegacy(2);
        assertEquals(99,queue.summary(PROJECT,OWNER,LINK).lastSent);
        assertEquals("Queued",next().row().get("student_name"));
        try {
            queue.captureDeletion(PROJECT,OWNER,LINK,STUDENT,RECORD,PARENT,"school_books");
            fail("Legacy receipt cannot prove child hierarchy");
        } catch (IllegalStateException expected) {}
        assertEquals(-1,queue.capture(PROJECT,OWNER,LINK,STUDENT,RECORD,"","student_profiles",
            java.util.Collections.singletonMap("student_name","Old")));
        assertTrue(queue.captureDeletion(PROJECT,OWNER,LINK,STUDENT,RECORD,"student_profiles")>0);
        queue.acknowledge(next(),1);
        assertEquals(7,next().expectedRevision);
        assertTrue(next().deleted);
        queue.acknowledge(next(),8);
        assertEquals(-1,queue.captureDeletion(PROJECT,OWNER,LINK,STUDENT,RECORD,"student_profiles"));
    }
    @Test public void pilotDrainCannotPublishExtendedOrDifferentStudentRecords(){
        Map<String,Object> curriculum=new HashMap<>();curriculum.put("education_board","CBSE");
        queue.capture(PROJECT,OWNER,LINK,STUDENT,OTHER_RECORD,"","school_curriculum_profiles",curriculum);
        String otherStudent="55555555555555555555555555555555";
        Map<String,Object> profile=new HashMap<>();profile.put("student_name","Other");
        queue.capture(PROJECT,OWNER,LINK,otherStudent,OTHER_RECORD,"","student_profiles",profile);
        add(OWNER,RECORD,"Own",0);
        assertNull(queue.nextPilot(PROJECT,OWNER,LINK,STUDENT,false,true,Long.MAX_VALUE));
        assertFalse(queue.hasPilotRetryableHead(PROJECT,OWNER,LINK,STUDENT,false,true));
        DigitalStudyOutbox.Entry entry=queue.nextPilot(PROJECT,OWNER,LINK,STUDENT,true,false,Long.MAX_VALUE);
        assertNotNull(entry);assertEquals(RECORD,entry.recordId);
        queue.acknowledge(entry,1);
        assertFalse(queue.hasPilotRetryableHead(PROJECT,OWNER,LINK,STUDENT,true,true));
        assertEquals(2,queue.summary(PROJECT,OWNER,LINK).pending);
        assertNotNull(queue.next(PROJECT,OWNER,LINK,Long.MAX_VALUE)); // preserved, never discarded
    }
    @Test public void extendedDrainSelectsOnlyExplicitStudentAndCategory(){
        java.util.List<String> server=java.util.Arrays.asList("profile","progress","curriculum","digital_content","quiz_results");
        java.util.List<String> consent=java.util.Collections.singletonList("curriculum");
        add(OWNER,RECORD,"Pilot",0);
        Map<String,Object> curriculum=new HashMap<>();curriculum.put("education_board","CBSE");
        String foreign="55555555555555555555555555555555";
        queue.capture(PROJECT,OWNER,LINK,foreign,OTHER_RECORD,"","school_curriculum_profiles",curriculum);
        queue.capture(PROJECT,OWNER,LINK,STUDENT,OTHER_RECORD,"","school_curriculum_profiles",curriculum);
        assertNull(queue.nextExtended(PROJECT,OWNER,LINK,STUDENT,java.util.Collections.emptyList(),server,Long.MAX_VALUE));
        assertNull(queue.nextExtended(PROJECT,OWNER,LINK,STUDENT,consent,java.util.Collections.singletonList("quiz_results"),Long.MAX_VALUE));
        DigitalStudyOutbox.Entry row=queue.nextExtended(PROJECT,OWNER,LINK,STUDENT,consent,server,Long.MAX_VALUE);
        assertNotNull(row);assertEquals(STUDENT,row.student);assertEquals("school_curriculum_profiles",row.table);
        queue.acknowledge(row,1);
        assertFalse(queue.hasExtendedRetryableHead(PROJECT,OWNER,LINK,STUDENT,consent,server));
        assertEquals(2,queue.summary(PROJECT,OWNER,LINK).pending);
    }

}
