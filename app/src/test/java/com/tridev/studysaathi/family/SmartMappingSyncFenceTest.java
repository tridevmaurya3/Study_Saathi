package com.tridev.studysaathi.family;
import org.junit.Test;
import static org.junit.Assert.*;
public class SmartMappingSyncFenceTest {
    private static final String ID="aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    @Test public void acceptsOnlyExactIdentityGenerationAndConsent(){
        assertTrue(SmartMappingSyncFence.matches("h","s",ID,3,"h","s",ID,3,true,true,false));
        assertFalse(SmartMappingSyncFence.matches("h","s",ID,3,"other","s",ID,3,true,true,false));
        assertFalse(SmartMappingSyncFence.matches("h","s",ID,3,"h","other",ID,3,true,true,false));
        assertFalse(SmartMappingSyncFence.matches("h","s",ID,3,"h","s","bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",3,true,true,false));
        assertFalse(SmartMappingSyncFence.matches("h","s",ID,3,"h","s",ID,4,true,true,false));
    }
    @Test public void cancelLogoutRestoreOrInvalidIdentityNeverPublishes(){
        assertFalse(SmartMappingSyncFence.matches("h","s",ID,3,"h","s",ID,3,true,false,false));
        assertFalse(SmartMappingSyncFence.matches("h","s",ID,3,"h","s",ID,3,false,true,false));
        assertFalse(SmartMappingSyncFence.matches("h","s",ID,3,"h","s",ID,3,true,true,true));
        assertFalse(SmartMappingSyncFence.matches("h","s",ID,0,"h","s",ID,0,true,true,false));
        assertFalse(SmartMappingSyncFence.matches("h","s","bad",3,"h","s","bad",3,true,true,false));
    }
}
