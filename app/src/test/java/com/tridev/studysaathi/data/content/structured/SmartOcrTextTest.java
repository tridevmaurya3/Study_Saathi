package com.tridev.studysaathi.data.content.structured;

import org.junit.Test;
import static org.junit.Assert.*;

public class SmartOcrTextTest {
    @Test public void hindiProseReflowsWithoutAlteringRaw() {
        String raw = "घड़ी में समय देखना और पूछने वाले व्यक्ति को बताना, यह\nआपको ज्ञात ही है। यह कार्य आप हिन्दी और अंग्रेजी\nदोनों ही भाषाओं में अच्छी तरह से कर सकते हैं।";
        StructuredOcr.Document doc = StructuredOcr.parse(raw);
        assertEquals(raw, doc.raw);
        assertEquals(raw.replace('\n',' '), doc.blocks.get(0).displayText());
    }
    @Test public void paragraphBoundariesRemain() {
        String raw = "This is a long first paragraph which continues\non the next scanned line.\n\nयह एक नया वाक्य है।";
        StructuredOcr.Document doc = StructuredOcr.parse(raw);
        assertEquals(2, doc.blocks.size());
        assertTrue(doc.blocks.get(0).displayText().endsWith("line."));
        assertEquals("यह एक नया वाक्य है।", doc.blocks.get(1).displayText());
    }
    @Test public void knownFixesDoNotMutateStoredSource() {
        String raw = "मध्यम पुष के लिए सदैव युष्मद् शब्द का प्रयोग होता है।\nअस्मद् और युष्मद् शब्दोके रूप समान हैं।";
        StructuredOcr.Document doc = StructuredOcr.parse(raw);
        assertEquals(raw, doc.raw);
        assertTrue(doc.blocks.get(0).displayText().contains("मध्यम पुरुष के लिए"));
        assertTrue(doc.blocks.get(0).displayText().contains("शब्दों के रूप"));
        assertEquals("सभी लिङ्ग-वचन प्रयोग", SmartOcrText.correct("सभी लिङ्-वचन प्रयो"));
        assertEquals("सभी लिङ्ग-वचन प्रयोग", SmartOcrText.correct("सभी लिङ्ग-वचन प्रयोग"));
    }
    @Test public void clockCaptionsRecognizedWithTrailingSplitAndRawPreserved() {
        String raw = "नीचे दिए गए चित्रों और समय का ध्यान से अवलोकन करें।\n12 12 12 12 1\n1 1\n10 10\n9\n२\n6 6 6\n6\nएकवादनम् द्विवादनम् त्रिवादनम्\nद्वादशवादनम्\n12 12 11\n12\n(I\n8\n1 6 6\n6\nचतुर्वादनम् पञ्चवादनम् षड्वादनम् सप्तवादनम्";
        StructuredOcr.Document doc = StructuredOcr.parse(raw);
        assertEquals(raw, doc.raw);
        assertEquals(3, doc.blocks.size());
        assertEquals(StructuredOcr.Kind.CLOCKS, doc.blocks.get(1).kind);
        assertEquals(4, doc.blocks.get(1).rows.size());
        assertEquals("12:00", doc.blocks.get(1).rows.get(3).get(1));
        assertTrue(doc.blocks.get(1).text.contains("12 12"));
        assertEquals(StructuredOcr.Kind.CLOCKS, doc.blocks.get(2).kind);
        assertEquals("5:00", doc.blocks.get(2).rows.get(1).get(1));
        assertTrue(StructuredOcr.html(raw).contains("verify against original diagram"));
    }
    @Test public void numbersInMathNeverBecomeClock() {
        String raw = "12 12 12 12\n12 + 4 = 16\nएकवादनम् द्विवादनम् त्रिवादनम्";
        assertFalse(StructuredOcr.parse(raw).blocks.stream().anyMatch(b -> b.kind == StructuredOcr.Kind.CLOCKS));
    }
    @Test public void uncertainCaptionDoesNotInventTime() {
        String raw = "12 12 12\n6 6 6\nएकवादनम् अज्ञातम् त्रिवादनम्";
        assertFalse(StructuredOcr.parse(raw).blocks.stream().anyMatch(b -> b.kind == StructuredOcr.Kind.CLOCKS));
        assertEquals(-1, SmartOcrText.captionHour("अज्ञातम्"));
    }
    @Test public void clockCaptionDoesNotPretendToReadHands() {
        assertEquals(12, SmartOcrText.captionHour("द्वादशवादनम्"));
        assertEquals(11, SmartOcrText.captionHour("एकादशवादनम्"));
        assertEquals(-1, SmartOcrText.captionHour("द्वादशवादनतः"));
    }
}
