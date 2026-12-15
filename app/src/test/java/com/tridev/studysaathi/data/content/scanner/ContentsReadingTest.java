package com.tridev.studysaathi.data.content.scanner;

import com.tridev.studysaathi.data.content.model.BookContentsScanResult;
import com.tridev.studysaathi.data.content.parser.BookContentsTextParser;
import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public class ContentsReadingTest {
    @Test public void joinsTenMixedScriptRowsWithSeparatePageNumberColumn() {
        List<OcrReadingOrder.Span> latin = new ArrayList<>();
        List<OcrReadingOrder.Span> devanagari = new ArrayList<>();
        devanagari.add(span("पाठ-सूची", 150, 0, 240));
        String[] titles = {"पुनरावृत्तिः", "प्रथमः पुरुषः", "मध्यम-उत्तम पुरुषः", "कः समयः",
                "कारकः", "चत्वारि लघुकथाः", "तिथयः", "केन किं वर्धते", "सुभाषितानि", "लुब्धः राजा"};
        String[] numbers = {"१", "२", "३", "४", "५", "६", "७", "८", "९", "१०"};
        int[] pages = {6, 27, 40, 51, 55, 73, 81, 87, 92, 98};
        for (int i = 0; i < titles.length; i++) {
            int y = 30 + i * 20;
            devanagari.add(span(numbers[i] + ". " + titles[i], 15, y, 156));
            latin.add(span(numbers[i] + ". f# aa?", 15, y, 156));
            latin.add(span("(" + (i + 1) + " English title)", 166, y + 1, 300));
            latin.add(span(String.valueOf(pages[i]), 488, y + 4, 510));
        }
        String text = OcrReadingOrder.combine(latin, devanagari, true);
        BookContentsScanResult result = BookContentsTextParser.parse(1, "contents.jpg", text);
        assertTrue(result.isSuccessful());
        assertFalse(text.contains("f#"));
        assertEquals(10, result.getChapterCandidates().size());
        for (int i = 0; i < titles.length; i++) {
            BookContentsScanResult.ChapterCandidate chapter = result.getChapterCandidates().get(i);
            assertEquals(String.valueOf(i + 1), chapter.getChapterNumber());
            assertEquals(pages[i], chapter.getStartPageNumber());
            assertTrue(chapter.getChapterTitle().startsWith(titles[i]));
        }
    }

    @Test public void preservesEnglishRowsAndDevanagariDigitsInsideTitle() {
        String text = "Chapter 4 Playing with Numbers  51\n"
                + "५। संस्कृतम् भागः २  ५५\n१०. लुब्धः राजा (Greedy King)९८";
        BookContentsScanResult result = BookContentsTextParser.parse(1, "contents.jpg", text);
        assertEquals(3, result.getChapterCandidates().size());
        assertEquals("Playing with Numbers", result.getChapterCandidates().get(0).getChapterTitle());
        assertEquals("संस्कृतम् भागः २", result.getChapterCandidates().get(1).getChapterTitle());
        assertEquals(98, result.getChapterCandidates().get(2).getStartPageNumber());
    }

    @Test public void preservesRepeatedLinesOnSeparatePhysicalRows() {
        OcrReadingOrder.Span first = span("पठति", 10, 10, 100);
        OcrReadingOrder.Span second = span("पठति", 10, 30, 100);
        assertEquals("पठति\nपठति", OcrReadingOrder.combine(
                Arrays.asList(span("qaf", 10, 10, 100)), Arrays.asList(first, second), false));
    }

    private static OcrReadingOrder.Span span(String text, int left, int top, int right) {
        return new OcrReadingOrder.Span(text, left, top, right, top + 12);
    }
}
