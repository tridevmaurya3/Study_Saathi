package com.tridev.studysaathi.data.content.structured;

import org.junit.Test;
import static org.junit.Assert.*;

public class StructuredOcrTest {
    @Test public void sanskritCellsAndRawSource() {
        String source = "एकवचन\tद्विवचन\tबहुवचन\nगजः\tगजौ\tगजाः\nवृक्षः\tवृक्षौ\tवृक्षाः";
        StructuredOcr.Document result = StructuredOcr.parse(source);
        assertEquals(source, result.raw);
        assertEquals(StructuredOcr.Kind.TABLE, result.blocks.get(0).kind);
        assertEquals("गजाः", result.blocks.get(0).rows.get(1).get(2));
    }
    @Test public void ambiguousOldTextRemainsVisible() {
        String raw = "गजः\nहाथी\nगजौ\nगजाः\n";
        StructuredOcr.Document result = StructuredOcr.parse(raw);
        assertEquals(raw, result.raw);
        for (StructuredOcr.Block block : result.blocks)
            assertNotEquals(StructuredOcr.Kind.TABLE, block.kind);
        assertEquals("गजः\nहाथी\nगजौ\nगजाः", result.blocks.get(0).text);
    }
    @Test public void mathematicsAndHindiVerse() {
        StructuredOcr.Document document = StructuredOcr.parse("A = 12 × 7 = 84\n\nविद्या ददाति विनयम्॥");
        assertEquals(StructuredOcr.Kind.EQUATION, document.blocks.get(0).kind);
        assertEquals(StructuredOcr.Kind.VERSE, document.blocks.get(1).kind);
    }
    @Test public void englishHtmlTableAndEscaping() {
        String rendered = StructuredOcr.html("| Tense | Example |\n| --- | --- |\n| Present | I read. |\n\n<script>alert(1)</script>");
        assertTrue(rendered.contains("<table>"));
        assertTrue(rendered.contains("<td>Present</td>"));
        assertTrue(rendered.contains("&lt;script&gt;"));
        assertFalse(rendered.contains("<script>"));
    }
    @Test public void longPageNotTruncated() {
        String raw = new String(new char[30000]).replace('\0', 'क');
        assertEquals(raw, StructuredOcr.parse(raw).blocks.get(0).text);
    }
    @Test public void missingCellNotInvented() {
        String source = "A\tB\tC\n1\t2\n3\t4\t5";
        for (StructuredOcr.Block block : StructuredOcr.parse(source).blocks)
            assertNotEquals(StructuredOcr.Kind.TABLE, block.kind);
    }
}
