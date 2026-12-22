package com.tridev.studysaathi;
import org.junit.Test;
import static org.junit.Assert.*;
public class PrivateReleaseDiagnosticsTest {
    @Test public void allowlistedCodesAndStatusMustMatch(){
        assertEquals("FAMILY_LOOKUP_REJECTED",PrivateReleaseDiagnostics.responseCode(401,"FAMILY_LOOKUP_REJECTED"));
        assertEquals("SHARED_API_KEY",PrivateReleaseDiagnostics.responseCode(503,"SHARED_API_KEY"));
        assertEquals("AUTH_REJECTED",PrivateReleaseDiagnostics.responseCode(401,"SHARED_API_KEY"));
        assertEquals("SERVICE_UNAVAILABLE",PrivateReleaseDiagnostics.responseCode(503,"SECRET_TOKEN"));
        assertEquals("REQUEST_UNAVAILABLE",PrivateReleaseDiagnostics.responseCode(409,"raw-uid"));
        assertEquals("DISABLED",PrivateReleaseDiagnostics.responseCode(503,"DISABLED"));
    }
    @Test public void responseCachePolicy(){
        assertTrue(PrivateReleaseDiagnostics.noStore("private, No-Store, max-age=0"));
        assertFalse(PrivateReleaseDiagnostics.noStore("no-cache, max-age=0"));
        assertFalse(PrivateReleaseDiagnostics.noStore("x-no-store"));
        assertFalse(PrivateReleaseDiagnostics.noStore(null));
    }
    @Test public void noRawErrorText(){
        assertFalse(PrivateReleaseDiagnostics.message(new Exception("secret-uid: token")).contains("secret-uid"));
        assertTrue(PrivateReleaseDiagnostics.message(new PrivateReleaseDiagnostics.Failure("FAMILY_API_KEY")).contains("[FAMILY_API_KEY]"));
    }
    @Test public void providerCompatibilityKeepsFailClosedDiagnosticContract(){
        // V2 changes only server-side Family provider eligibility, not the wire protocol.
        for(String role:new String[]{"FAMILY","SHARED"}){
            for(String suffix:new String[]{"TOKEN_INVALID","IDENTITY_REJECTED","SESSION_REVOKED","ACCOUNT_REJECTED"}){
                String code=role+"_"+suffix;
                assertEquals(code,PrivateReleaseDiagnostics.responseCode(401,code));
                assertEquals("SERVICE_UNAVAILABLE",PrivateReleaseDiagnostics.responseCode(503,code));
                String message=PrivateReleaseDiagnostics.message(new PrivateReleaseDiagnostics.Failure(code));
                assertTrue(message.contains("["+code+"]"));
                assertTrue(message.contains("No access granted"));
            }
            assertEquals(role+"_NOT_AUTHORIZED",PrivateReleaseDiagnostics.responseCode(403,role+"_NOT_AUTHORIZED"));
        }
        assertEquals("AUTH_REJECTED",PrivateReleaseDiagnostics.responseCode(401,"FAMILY_TOKEN_INVALID raw-token"));
    }
}
