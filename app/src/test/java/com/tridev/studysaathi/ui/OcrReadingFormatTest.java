package com.tridev.studysaathi.ui;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.List;

public class OcrReadingFormatTest {
    @Test public void formatsContentsAndPreservesUnverifiedPage() {
        List<OcrReadingFormat.Block> b = OcrReadingFormat.parse(
                "6.चत्वारः लघुकथाः (Four Short-stories)\n73\n7.\nतिथि-ज्ञानम् (Knowing of Hindi Dates)\n81\n"
                + "9,सुभाषितानि श्लोकानि (Quotable Sayings)\n92\n0,लुब्धः नृपतिः (Greedy King)\n98\n\n"
                + "Saved chapter page 2 (printed page not verified)\nवन्दना\n(Worship)");
        assertEquals(OcrReadingFormat.Kind.HEADING, b.get(0).kind);
        assertEquals("73", b.get(1).number);
        assertEquals("81", b.get(2).number);
        assertEquals("0, लुब्धः नृपतिः", b.get(4).text); // do not guess 10
        assertEquals("98", b.get(4).number);
        assertEquals(OcrReadingFormat.Kind.PAGE, b.get(5).kind);
        assertEquals("(Worship)", b.get(6).detail);
    }
    @Test public void separatesVerseAndMeaningWithoutChangingWords() {
        List<OcrReadingFormat.Block> b = OcrReadingFormat.parse(
                "सर्वे भवन्तु सुखिनः, सर्वे सन्तु निरामयाः।\n1\nसर्वे भद्राणि पश्यन्तु, मा कश्चिद् दुःखभाग् भवेत्॥\n"
                + "अर्थ- सभी लोग सुखी हों।\nसभी प्रसन्न हों।\nगुरुर्ब्रह्मा गुरुर्विष्णुः, गुरुर्देवो महेश्वरः।\n2\nगुरुः साक्षात् परब्रह्म, तस्मै श्रीगुरवे नमः॥");
        assertEquals(OcrReadingFormat.Kind.VERSE, b.get(0).kind);
        assertEquals("1", b.get(0).number);
        assertTrue(b.get(0).text.contains("मा कश्चिद्"));
        assertEquals(OcrReadingFormat.Kind.MEANING, b.get(1).kind);
        assertEquals("सभी प्रसन्न हों।", b.get(2).text);
        assertEquals("2", b.get(3).number);
    }
    @Test public void plainTextAndNumbersRemainVisible() {
        List<OcrReadingFormat.Block> b = OcrReadingFormat.parse("Science lesson\n1. Water\n73\nअनेक उदाहरण हैं।");
        assertEquals(4, b.size());
        assertEquals("73", b.get(2).text);
        assertEquals(OcrReadingFormat.Kind.TEXT, b.get(3).kind);
        assertTrue(OcrReadingFormat.parse("").isEmpty());
    }
}
