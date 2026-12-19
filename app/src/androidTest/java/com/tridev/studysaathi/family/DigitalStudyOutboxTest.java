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
}
