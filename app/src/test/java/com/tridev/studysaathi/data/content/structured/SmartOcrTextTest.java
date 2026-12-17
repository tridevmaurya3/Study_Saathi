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
    @Test public void fractionalCaptionTimesFromBook() {
        String raw="12 12 12\n3 6 9\nसपाद द्विवादनम् सार्ध त्रिवादनम् पादोन चतुर्वादनम्\n"
                +"12 12\n10 2 6 6\nदश-पल-पूर्व-द्वादशवादनम् दश-पल-उत्तर-द्वादशवादनम्";
        StructuredOcr.Document doc=StructuredOcr.parse(raw);
        assertEquals(raw,doc.raw);
        assertEquals(2,doc.blocks.size());
        assertEquals("2:15",doc.blocks.get(0).rows.get(0).get(1));
        assertEquals("3:30",doc.blocks.get(0).rows.get(1).get(1));
        assertEquals("3:45",doc.blocks.get(0).rows.get(2).get(1));
        assertEquals("11:50",doc.blocks.get(1).rows.get(0).get(1));
        assertEquals("12:10",doc.blocks.get(1).rows.get(1).get(1));
        assertEquals("4:30",SmartOcrText.captionTime("सार्धचतुर्वादनम्"));
        assertEquals("8:00",SmartOcrText.captionTime("अष्टवादनम्"));
        assertEquals("11:45",SmartOcrText.captionTime("पादोन द्वादशवादनम्"));
    }
    @Test public void oldNumericHeaderDoesNotPreventParagraphReflow() {
        String raw="केः समग्रुः?\n4\n(What is the time? ) 5\nघड़ी में समय देखना और पूछने वाले व्यक्ति को बताना, यह\nआपको ज्ञात ही है। यह कार्य आप कर सकते हैं।";
        String upgraded=StructuredOcr.upgradeStoredText(raw);
        assertTrue(upgraded.contains("यह आपको ज्ञात"));
        assertTrue(upgraded.contains("\n4\n"));
        assertEquals(upgraded,StructuredOcr.upgradeStoredText(upgraded));
        assertEquals(raw,StructuredOcr.parse(raw).raw);
    }
    @Test public void automaticUpgradePreservesExerciseBlanksAndTable() {
        String raw="अहं ______ वादने उत्तिष्ठामि।\nततः ______ विद्यालयं गच्छामि।\n\nनाम\tअंक\nअजय\t45";
        assertEquals(raw,StructuredOcr.upgradeStoredText(raw));
    }
    @Test public void freshOcrMustNotDropExistingTokens() {
        String raw="This is a long saved sentence with important details for study.";
        assertEquals(raw,StructuredOcr.selectAutomaticReread(raw,"This is a wrong sentence."));
        assertEquals("New content",StructuredOcr.selectAutomaticReread("","New content"));
        assertEquals(raw,StructuredOcr.selectAutomaticReread(raw,raw));
    }
    @Test public void freshOcrMayRecoverSmallAdditionalSourceCoverage() {
        String raw="This is a long saved sentence with important details for study.";
        String fresh="This is a long saved sentence with important details for daily study.";
        assertEquals(fresh,StructuredOcr.selectAutomaticReread(raw,fresh));
    }
    @Test public void allNineteenReferenceCaptionsInFourPageTimeLesson() {
        String[] captions={"द्वादशवादनम्","एकवादनम्","द्विवादनम्","त्रिवादनम्","चतुर्वादनम्","पञ्चवादनम्","षड्वादनम्","सप्तवादनम्","अष्टवादनम्","नववादनम्","दशवादनम्","एकादश वादनम्","सपाद द्विवादनम्","सार्ध त्रिवादनम्","पादोन चतुर्वादनम्","दश-पल-पूर्व-द्वादशवादनम्","दश-पल-उत्तर-द्वादशवादनम्","अष्टवादनम्","सार्धचतुर्वादनम्"};
        String[] expected={"12:00","1:00","2:00","3:00","4:00","5:00","6:00","7:00","8:00","9:00","10:00","11:00","2:15","3:30","3:45","11:50","12:10","8:00","4:30"};
        for(int i=0;i<captions.length;i++)assertEquals(expected[i],SmartOcrText.captionTime(captions[i]));
    }
}
