package com.tridev.studysaathi.data.ai;

import org.junit.Test;
import static org.junit.Assert.*;

public class LearningDisplayTextTest {
    @Test public void hidesMetadataWithoutDeletingQuestions() {
        String input="Practice questions:\n1. What is food?\nAnswer references:\n- Food: [[VERIFIED_BOOK_PAGE page=7 title=\"Saved chapter page 7\"]]\n🔎 Saved chapter evidence: page 7, 9, 10 • Citation coverage 1/3";
        assertEquals("Practice questions:\n1. What is food?",LearningDisplayText.clean(input));
    }
    @Test public void hindiBoldAndMathRemainReadable() {
        String input="3. **फल और सब्जियां (Fruits and vegetables)**: 2*3 = 6";
        assertEquals("3. फल और सब्जियां (Fruits and vegetables): 2*3 = 6",LearningDisplayText.plain(input));
        assertTrue(LearningDisplayText.runs(input).get(1).bold);
        assertEquals("x ** 2",LearningDisplayText.plain("x ** 2"));
    }
    @Test public void oldHindiMarkersAndInlineText() {
        assertEquals("",LearningDisplayText.clean("[VERIFIED_BOOK_PAGE page=10 title=\"Chapter\"]\n🔎 सेव अध्याय प्रमाण: पृष्ठ 7 • उद्धरण कवरेज 2/3"));
        assertEquals("Read Page 7.",LearningDisplayText.clean("Read Page 7."));
    }
}
