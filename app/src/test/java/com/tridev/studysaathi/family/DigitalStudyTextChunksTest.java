package com.tridev.studysaathi.family;
import org.junit.Test;
import java.util.ArrayList;
import static org.junit.Assert.*;
public class DigitalStudyTextChunksTest {
    @Test public void unicodeRoundTripAcrossBoundaries() {
        String input = "a".repeat(DigitalStudyTextChunks.MAX_CHUNK_BYTES - 1) + "हिन्दी📚" + "क".repeat(60000);
        DigitalStudyTextChunks.Encoded e = DigitalStudyTextChunks.encode(input);
        assertTrue(e.chunks.size() > 1);
        assertEquals(input, DigitalStudyTextChunks.decode(e.chunks, e.byteCount, e.sha256));
    }
    @Test(expected=IllegalArgumentException.class)
    public void corruptChunkRejected() {
        DigitalStudyTextChunks.Encoded e = DigitalStudyTextChunks.encode("Study Saathi");
        DigitalStudyTextChunks.decode(java.util.Collections.singletonList("Study SaathX"), e.byteCount, e.sha256);
    }
    @Test(expected=IllegalArgumentException.class)
    public void incompleteRecordRejected() {
        DigitalStudyTextChunks.Encoded e = DigitalStudyTextChunks.encode("a".repeat(140000));
        ArrayList<String> parts = new ArrayList<>(e.chunks);
        parts.remove(parts.size()-1);
        DigitalStudyTextChunks.decode(parts, e.byteCount, e.sha256);
    }
    @Test(expected=IllegalArgumentException.class)
    public void oversizedRecordRejectedWithoutTruncation() {
        DigitalStudyTextChunks.encode("क".repeat(800000));
    }
    @Test(expected=IllegalArgumentException.class)
    public void malformedUnicodeRejected() { DigitalStudyTextChunks.encode("\uD800"); }
}
