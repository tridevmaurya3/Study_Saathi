package com.tridev.studysaathi.cloud;

import org.junit.Test;
import static org.junit.Assert.*;

public class CloudBackupLimitsTest {
    @Test public void batchCoverage() {
        for (int count : new int[]{1,12,13,40,100,320}) {
            int cursor=0;
            while(cursor<count){
                int end=CloudBackupLimits.endOfBatch(cursor,count);
                assertTrue(end>cursor && end<=count);
                assertTrue((end-cursor)*CloudBackupLimits.CHUNK_CHARACTERS<=5_400_000);
                cursor=end;
            }
            assertEquals(count,cursor);
        }
    }
    @Test public void capacityAndBoundary() {
        long raw=CloudBackupLimits.MAX_RAW_BYTES;
        long encoded=((raw+1024+2)/3)*4;
        assertTrue(raw>25L*1024*1024);
        assertTrue(encoded<=((long)CloudBackupLimits.CHUNK_CHARACTERS)*CloudBackupLimits.MAX_CHUNKS);
        assertEquals(0,CloudBackupLimits.CHUNK_CHARACTERS%4);
        assertTrue(CloudBackupLimits.validCount(320));
        assertFalse(CloudBackupLimits.validCount(321));
        assertFalse(CloudBackupLimits.validCount(0));
    }
    @Test public void legacyAndGenerationRouting() {
        assertFalse(CloudBackupLimits.usesGeneration(null));
        assertFalse(CloudBackupLimits.usesGeneration(""));
        assertTrue(CloudBackupLimits.usesGeneration("generation_v2"));
        try {CloudBackupLimits.usesGeneration("unsupported");fail("Unsupported storage accepted");}
        catch(IllegalArgumentException expected){}
        assertTrue(CloudBackupLimits.safeGenerationId("backup_123_abc-def"));
        assertFalse(CloudBackupLimits.safeGenerationId("../old"));
        assertFalse(CloudBackupLimits.safeGenerationId("a/b"));
    }
}
