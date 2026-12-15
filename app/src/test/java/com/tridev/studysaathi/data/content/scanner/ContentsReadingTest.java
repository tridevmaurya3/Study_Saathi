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

    @Test public void followsChapterLabelsOnTheirOwnLines() {
        String text = "Contents\nChapter 1\nAn Introduction 9\n"
                + "Chapter 2\nMaking Sense of Motion 27\n"
                + "Chapter 3\nWorkshop Projects\n"
                + "Chapter 4\n5. The Next Numbered Row 52";
        var chapters = BookContentsTextParser.parse(1, "contents.jpg", text).getChapterCandidates();
        assertEquals(4, chapters.size());
        assertEquals("1", chapters.get(0).getChapterNumber());
        assertEquals("An Introduction", chapters.get(0).getChapterTitle());
        assertEquals(9, chapters.get(0).getStartPageNumber());
        assertEquals("2", chapters.get(1).getChapterNumber());
        assertEquals(27, chapters.get(1).getStartPageNumber());
        assertEquals("3", chapters.get(2).getChapterNumber());
        assertEquals(0, chapters.get(2).getStartPageNumber());
        assertEquals("5", chapters.get(3).getChapterNumber());
    }

    @Test public void associatesThePageColumnOnSlantedIndexRows() {
        var latin = List.of(
                new OcrReadingOrder.Span("1. Living world", 20, 102, 230, 119, -.04),
                new OcrReadingOrder.Span("2. Matter", 20, 137, 200, 154, -.06),
                new OcrReadingOrder.Span("3. Beyond Earth", 20, 171, 270, 188, -.075),
                span("16", 472, 91, 490), span("29", 472, 113, 490), span("42", 472, 148, 490));
        var chapters = BookContentsTextParser.parse(2, "slanted.jpg",
                OcrReadingOrder.combine(latin, List.of(), true)).getChapterCandidates();
        assertEquals(3, chapters.size());
        assertEquals(16, chapters.get(0).getStartPageNumber());
        assertEquals(29, chapters.get(1).getStartPageNumber());
        assertEquals(42, chapters.get(2).getStartPageNumber());
    }

    private static OcrReadingOrder.Span span(String text, int left, int top, int right) {
        return new OcrReadingOrder.Span(text, left, top, right, top + 12);
    }
}
