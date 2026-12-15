package com.tridev.studysaathi.data.content.scanner;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class SanskritContentsTitlesTest {
    @Test public void choosesGlossFromSameRowAndKeepsInternalSanskritParenthesis() {
        var rows = List.of(line("5. कारक (लकार) : परिचय (Cse and Tnse)55", 40));
        var latin = Arrays.asList(line("(Unrelated heading)", 67), line("5 (Case and Tense) 55", 40));
        var refined = SanskritContentsTitles.refine(rows, latin, Collections.emptyList(), Collections.emptyList());
        assertEquals("5. कारक (लकार) : परिचय (Case and Tense) 55", refined.get(0).text);
    }

    @Test public void correctsMixedScriptNativeTitleWithoutInventingChapterOrPageNumbers() {
        var rows = List.of(line("8. केन কি वर्धते? (Growth) 87", 40));
        var sharper = List.of(line("केन किं वर्धते? (Grovth)", 41));
        var refined = SanskritContentsTitles.refine(rows, Collections.emptyList(), sharper, Collections.emptyList());
        assertEquals("8. केन किं वर्धते? (Growth) 87", refined.get(0).text);
    }

    @Test public void recognizesSanskritSubjectMetadataOnly() {
        assertTrue(SanskritContentsTitles.isSanskrit("LANG_SANSKRIT"));
        assertTrue(SanskritContentsTitles.isSanskrit("संस्कृतम्"));
        assertTrue(SanskritContentsTitles.isSanskrit("sa"));
        assertFalse(SanskritContentsTitles.isSanskrit("Hindi हिंदी"));
        assertFalse(SanskritContentsTitles.isSanskrit("English"));
    }

    private static OcrReadingOrder.Span line(String text, int y) {
        return new OcrReadingOrder.Span(text, 12, y, 320, y + 12);
    }
}
