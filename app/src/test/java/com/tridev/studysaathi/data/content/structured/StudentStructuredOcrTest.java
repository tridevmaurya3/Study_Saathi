package com.tridev.studysaathi.data.content.structured;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.tridev.studysaathi.data.content.structured.StructuredOcr.Kind.*;

public class StudentStructuredOcrTest {
    @Test public void lessonBlocksAreTypedWithoutChangingSource() {
        String raw="NEED FOR FOOD\n\nAll living organisms need food.\n\nFunctions of Food\n\n• It provides energy.\n\nSeeds: Seeds are used as food.\n\nNote: Keep the original.\n\nActivity 1 — Sprout seeds\n\nMaterials required: water\n\nFig. 1.7 Seeds yielding oil";
        StructuredOcr.Document doc=StructuredOcr.parse(raw);
        assertEquals(raw,doc.raw);
        assertEquals(HEADING,doc.blocks.get(0).kind);
        assertEquals(PARAGRAPH,doc.blocks.get(1).kind);
        assertEquals(HEADING,doc.blocks.get(2).kind);
        assertEquals(LIST,doc.blocks.get(3).kind);
        assertEquals(DEFINITION,doc.blocks.get(4).kind);
        assertEquals(NOTE,doc.blocks.get(5).kind);
        assertEquals(ACTIVITY,doc.blocks.get(6).kind);
        assertEquals(ACTIVITY,doc.blocks.get(7).kind);
        assertEquals(CAPTION,doc.blocks.get(8).kind);
        for(StructuredOcr.Block block:doc.blocks) assertTrue(raw.contains(block.text));
    }
    @Test public void exerciseOptionsAndSymbolsStayInOrder() {
        String raw="1. Which one is a stem?\na. Carrot b. Radish c. Ginger d. Turnip\n\n2. Explain why.\n\nH₂O + CO₂ → O₂\n\nविद्या ददाति विनयम्॥";
        StructuredOcr.Document d=StructuredOcr.parse(raw);
        assertEquals(raw,d.raw);
        assertEquals(QUESTION,d.blocks.get(0).kind);
        assertEquals(OPTIONS,d.blocks.get(1).kind);
        assertEquals("a. Carrot",d.blocks.get(1).rows.get(0).get(0));
        assertEquals("d. Turnip",d.blocks.get(1).rows.get(1).get(1));
        assertEquals(QUESTION,d.blocks.get(2).kind);
        assertEquals(EQUATION,d.blocks.get(3).kind);
        assertEquals("H₂O + CO₂ → O₂",d.blocks.get(3).readingText());
        assertEquals(VERSE,d.blocks.get(4).kind);
        assertTrue(StructuredOcr.html(raw).contains("d. Turnip"));
    }
    @Test public void formattingDoesNotMakeUpAnswersOrTranslate() {
        String raw="3. Fill in the blank: _____\n\n[unclear] 37°C 25% µm";
        StructuredOcr.Document d=StructuredOcr.parse(raw);
        assertEquals(raw,d.raw);
        assertTrue(StructuredOcr.html(raw).contains("_____"));
        assertTrue(StructuredOcr.html(raw).contains("[unclear] 37°C 25% µm"));
    }
}
