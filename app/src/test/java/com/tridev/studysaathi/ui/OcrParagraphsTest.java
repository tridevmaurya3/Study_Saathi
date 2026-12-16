package com.tridev.studysaathi.ui;
import org.junit.Test;
import static org.junit.Assert.*;
public class OcrParagraphsTest {
    @Test public void paragraphsReflowWithoutChangingWords() {
        String input = "Heading\n\nThis is a long study paragraph split\nacross a scanned page and continued\non the next line.";
        assertEquals("Heading\n\nThis is a long study paragraph split across a scanned page and continued on the next line.",
                OcrParagraphs.format(input));
    }
    @Test public void verseNumberDoesNotStandAlone() {
        String input = "वन्दना\n(Worship)\nसर्वे भवन्तु सुखिनः।\n1\nसर्वे भद्राणि पश्यन्तु॥\nअर्थ- सभी लोग सुखी\nऔर स्वस्थ रहें।";
        String text = OcrParagraphs.format(input);
        assertTrue(text.contains("1  सर्वे भवन्तु सुखिनः।\nसर्वे भद्राणि पश्यन्तु॥"));
        assertTrue(text.contains("अर्थ- सभी लोग सुखी और स्वस्थ रहें।"));
        assertTrue(input.contains("\n1\n"));
    }
    @Test public void tableColumnsRemain() {
        assertTrue(OcrParagraphs.format("Title\n\nName  Number\nअ  1").contains("Name  Number"));
    }
}
