package com.tridev.studysaathi.family;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.*;
import org.junit.runner.RunWith;
import java.io.File;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class DigitalStudyExtendedConsentStoreTest {
    private File dir;
    private DigitalStudyExtendedConsentStore store;
    private final List<String> all=Arrays.asList("curriculum","digital_content","quiz_results");
    private final DigitalStudyExtendedConsentStore.Binding binding=binding("host","recipient",100);
    private static DigitalStudyExtendedConsentStore.Binding binding(String host,String recipient,long created){
        return new DigitalStudyExtendedConsentStore.Binding("test","owner",host,
                "11111111111111111111111111111111","22222222222222222222222222222222",recipient,1,created);
    }
    @Before public void setup(){
        dir=new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getNoBackupFilesDir(),
                "consent-test-"+UUID.randomUUID());
        store=new DigitalStudyExtendedConsentStore(dir);
    }
    @After public void close(){
        File[] files=dir.listFiles();if(files!=null)for(File file:files)file.delete();dir.delete();
    }
    @Test public void pendingHistoryRequiresSameWorkAndReceipt() throws Exception{
        UUID work=UUID.randomUUID();
        java.util.List<String> choices=Arrays.asList("quiz_results","smart_exam_results");
        DigitalStudyExtendedConsentStore.Receipt r=store.confirm(binding,all,choices,1000);
        assertTrue(store.saveHistories(r,work,3,()->true));
        store=new DigitalStudyExtendedConsentStore(dir);
        assertEquals(3,store.pendingHistories(r,work));
        assertEquals(0,store.pendingHistories(r,UUID.randomUUID()));
        assertFalse(store.saveHistories(r,work,1,()->false));
        assertEquals(3,store.pendingHistories(r,work));
        assertTrue(store.saveHistories(r,work,2,()->true));
        assertEquals(2,store.pendingHistories(r,work));
        DigitalStudyExtendedConsentStore.Receipt next=store.confirm(binding,all,choices,1001);
        assertEquals(0,store.pendingHistories(next,work));
        assertFalse(store.saveHistories(r,work,1,()->true));
        store.revokeAll();
        assertFalse(store.saveHistories(next,work,2,()->true));
    }
    @Test public void restartNeverExpandsScopesOrLeaksIdentity() throws Exception{
        assertNull(store.read(binding));
        DigitalStudyExtendedConsentStore.Receipt receipt=store.confirm(binding,all,Collections.singletonList("curriculum"),1000);
        DigitalStudyExtendedConsentStore reopened=new DigitalStudyExtendedConsentStore(dir);
        assertEquals(receipt.generation,reopened.read(binding).generation);
        assertEquals(Collections.singletonList("curriculum"),reopened.read(binding).scopes);
        assertNull(reopened.read(binding("other","recipient",100)));
        assertNull(reopened.read(binding("host","other",100)));
        assertNull(reopened.read(binding("host","recipient",200)));
        assertTrue(receipt.matchesServer(binding,all));
        assertFalse(receipt.matchesServer(binding,Collections.singletonList("quiz_results")));
    }
    @Test public void replacementAndRevocationFenceOldReceipt() throws Exception{
        DigitalStudyExtendedConsentStore.Receipt first=store.confirm(binding,all,all,1000);
        assertTrue(store.withCurrent(first,()->true,()->true));
        assertFalse(store.withCurrent(first,()->false,()->{fail("Wrong host");return true;}));
        DigitalStudyExtendedConsentStore.Receipt second=store.confirm(binding,all,all,1001);
        assertFalse(store.withCurrent(first,()->true,()->{fail("Old receipt");return true;}));
        assertTrue(store.withCurrent(second,()->true,()->true));
        assertTrue(store.revoke(binding));assertNull(store.read(binding));
        assertFalse(store.withCurrent(second,()->true,()->{fail("Revoked");return true;}));
    }
    @Test(expected=IllegalArgumentException.class) public void contentWithoutCurriculumCannotBeConfirmed() throws Exception{
        store.confirm(binding,all,Collections.singletonList("digital_content"),1000);
    }
    @Test(expected=IllegalArgumentException.class) public void cannotConfirmUnverifiedScope() throws Exception{
        store.confirm(binding,Collections.singletonList("curriculum"),all,1000);
    }
    @Test public void corruptedReceiptFailsClosed() throws Exception{
        store.confirm(binding,all,all,1000);
        File[] files=dir.listFiles();assertNotNull(files);assertEquals(1,files.length);
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(files[0])){out.write("invalid".getBytes(java.nio.charset.StandardCharsets.UTF_8));}
        assertNull(store.read(binding));
    }
    @Test public void cursorRecoversAndCannotAdvanceAfterReplacement() throws Exception{
        DigitalStudyExtendedConsentStore.Receipt first=store.confirm(binding,all,all,1000);
        assertTrue(store.saveQuizCursor(first,123,()->true));
        assertEquals(123,new DigitalStudyExtendedConsentStore(dir).quizCursor(first));
        DigitalStudyExtendedConsentStore.Receipt next=store.confirm(binding,all,all,1001);
        assertEquals(0,store.quizCursor(next));assertFalse(store.saveQuizCursor(first,999,()->true));
        assertEquals(1,store.list().size());
        store.revokeAll();assertTrue(store.list().isEmpty());assertFalse(store.saveQuizCursor(next,123,()->true));
    }
    @Test public void smartOnlyReceiptAndGenerationBoundCursor() throws Exception{
        List<String> smart=Collections.singletonList(DigitalStudyPublicationPolicy.SMART_EXAM);
        DigitalStudyExtendedConsentStore.Receipt first=store.confirm(binding,all,smart,1000);
        assertEquals(smart,store.read(binding).scopes);
        assertTrue(first.matchesServer(binding,Collections.singletonList("quiz_results")));
        assertFalse(first.matchesServer(binding,Collections.singletonList("curriculum")));
        String after="11111111-1111-1111-1111-111111111111";
        assertTrue(store.saveSmartCursor(first,after,()->true));
        assertEquals(after,new DigitalStudyExtendedConsentStore(dir).smartCursor(first));
        assertFalse(store.saveSmartCursor(first,"invalid",()->true));
        DigitalStudyExtendedConsentStore.Receipt next=store.confirm(binding,all,smart,1001);
        assertEquals("",store.smartCursor(next));
        assertFalse(store.saveSmartCursor(first,after,()->true));
        store.revokeAll();
        assertFalse(store.saveSmartCursor(next,after,()->true));
        assertEquals("",store.smartCursor(next));
    }
    @Test public void oldQuizReceiptCannotSaveSmartCursor() throws Exception{
        DigitalStudyExtendedConsentStore.Receipt quiz=store.confirm(binding,all,Collections.singletonList("quiz_results"),1000);
        assertFalse(quiz.scopes.contains(DigitalStudyPublicationPolicy.SMART_EXAM));
        assertFalse(store.saveSmartCursor(quiz,"",()->true));
    }
    @Test(expected=IllegalArgumentException.class) public void smartConsentRequiresVerifiedQuizGrant() throws Exception{
        store.confirm(binding,Collections.singletonList("curriculum"),Collections.singletonList(DigitalStudyPublicationPolicy.SMART_EXAM),1000);
    }
}
