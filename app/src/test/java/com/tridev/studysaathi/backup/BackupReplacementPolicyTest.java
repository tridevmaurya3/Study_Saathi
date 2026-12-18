package com.tridev.studysaathi.backup;
import org.junit.Test;
import java.util.*;
import java.io.ByteArrayInputStream;
import static org.junit.Assert.*;

public class BackupReplacementPolicyTest {
    @Test public void incompleteOrFailedUploadCannotDeletePrevious(){
        Set<String> pending=Collections.emptySet();
        assertFalse(BackupReplacementPolicy.mayDelete("old","old",pending));
        assertFalse(BackupReplacementPolicy.mayDelete("old","new-partial",pending));
        try{BackupReplacementPolicy.pendingAfterVerified("old",pending,"");fail("Empty successor accepted");}
        catch(IllegalArgumentException expected){}
    }
    @Test public void verifiedNewBackupRetiresOldOnly(){
        Set<String> pending=BackupReplacementPolicy.pendingAfterVerified("old",Collections.emptySet(),"new");
        assertEquals(Collections.singleton("old"),pending);
        assertTrue(BackupReplacementPolicy.mayDelete("new","old",pending));
        assertFalse(BackupReplacementPolicy.mayDelete("new","new",pending));
        assertFalse(BackupReplacementPolicy.mayDelete("new","unrelated",pending));
        assertFalse(BackupReplacementPolicy.mayDelete("", "old",pending));
    }
    @Test public void failedCleanupRemainsPendingAndNeverDeletesCurrent(){
        Set<String> pending=BackupReplacementPolicy.pendingAfterVerified("a",Collections.emptySet(),"b");
        pending=BackupReplacementPolicy.pendingAfterVerified("b",pending,"c");
        assertEquals(new HashSet<>(Arrays.asList("a","b")),pending);
        assertTrue(BackupReplacementPolicy.mayDelete("c","a",pending));
        assertTrue(BackupReplacementPolicy.mayDelete("c","b",pending));
        assertFalse(BackupReplacementPolicy.mayDelete("c","c",pending));
    }
    @Test public void repeatedPublicationAndFirstBackupAreSafe(){
        assertTrue(BackupReplacementPolicy.pendingAfterVerified("",Collections.emptySet(),"first").isEmpty());
        assertTrue(BackupReplacementPolicy.pendingAfterVerified("same",Collections.singleton("same"),"same").isEmpty());
    }
    @Test public void streamDigestDetectsTruncatedOrChangedBytes()throws Exception{
        String complete=BackupIntegrity.sha256(new ByteArrayInputStream(new byte[]{1,2,3}));
        assertEquals(complete,BackupIntegrity.sha256(new ByteArrayInputStream(new byte[]{1,2,3})));
        assertNotEquals(complete,BackupIntegrity.sha256(new ByteArrayInputStream(new byte[]{1,2})));
        assertNotEquals(complete,BackupIntegrity.sha256(new ByteArrayInputStream(new byte[]{1,2,4})));
    }
}
