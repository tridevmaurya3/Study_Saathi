package com.tridev.studysaathi.family;
import org.junit.Test;
import static org.junit.Assert.*;
public class DigitalStudyReleaseTestGateTest {
    @Test public void debugRequiresOptIn(){assertFalse(DigitalStudyReleaseTestGate.permits(true,false,false,"x","","",false));assertTrue(DigitalStudyReleaseTestGate.permits(true,true,false,"x","","",false));}
    @Test public void releaseRequiresDedicatedProjectAndVerifiedTester(){
        String hash;
        try{byte[] raw=java.security.MessageDigest.getInstance("SHA-256").digest("tester@example.test".getBytes(java.nio.charset.StandardCharsets.UTF_8));StringBuilder s=new StringBuilder();for(byte b:raw)s.append(String.format(java.util.Locale.ROOT,"%02x",b&255));hash=s.toString();}catch(Exception e){throw new AssertionError(e);}
        assertTrue(DigitalStudyReleaseTestGate.permits(false,true,true,"study-saathi-family-connect",hash," Tester@Example.Test ",true));
        assertFalse(DigitalStudyReleaseTestGate.permits(false,true,false,"study-saathi-family-connect",hash,"tester@example.test",true));
        assertFalse(DigitalStudyReleaseTestGate.permits(false,false,true,"study-saathi-family-connect",hash,"tester@example.test",true));
        assertFalse(DigitalStudyReleaseTestGate.permits(false,true,true,"family-hub-1bebe",hash,"tester@example.test",true));
        assertFalse(DigitalStudyReleaseTestGate.permits(false,true,true,"study-saathi-family-connect",hash,"other@example.test",true));
        assertFalse(DigitalStudyReleaseTestGate.permits(false,true,true,"study-saathi-family-connect",hash,"tester@example.test",false));
        assertFalse(DigitalStudyReleaseTestGate.permits(false,true,true,"study-saathi-family-connect","","tester@example.test",true));

        assertTrue(DigitalStudyReleaseTestGate.permitsHostLink(false,true,true,"study-saathi-family-connect",hash,"tester@example.test",true));
        assertFalse(DigitalStudyReleaseTestGate.permitsHostLink(false,true,true,"study-saathi-family-connect",hash,"other@example.test",true));
        assertFalse(DigitalStudyReleaseTestGate.permitsHostLink(false,true,true,"study-saathi-family-connect",hash,"tester@example.test",false));
        assertFalse(DigitalStudyReleaseTestGate.permitsHostLink(false,true,false,"study-saathi-family-connect",hash,"tester@example.test",true));
        assertFalse(DigitalStudyReleaseTestGate.permitsHostLink(false,false,true,"study-saathi-family-connect",hash,"tester@example.test",true));
        assertFalse(DigitalStudyReleaseTestGate.permitsHostLink(true,true,true,"study-saathi-family-connect",hash,"tester@example.test",true));
        assertFalse(DigitalStudyReleaseTestGate.permitsHostLink(false,true,true,"other-project",hash,"tester@example.test",true));
    }
    @Test public void linkingRetainsOriginalIdentity(){
        assertTrue(DigitalStudyReleaseTestGate.sameHostIdentity("uid","Tester@example.test","uid","tester@example.test"));
        assertFalse(DigitalStudyReleaseTestGate.sameHostIdentity("uid","tester@example.test","new-uid","tester@example.test"));
        assertFalse(DigitalStudyReleaseTestGate.sameHostIdentity("uid","tester@example.test","uid","other@example.test"));
        assertFalse(DigitalStudyReleaseTestGate.sameHostIdentity("uid","tester@example.test",null,null));
    }
}
