package com.tridev.studysaathi.data.content.scanner;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

/** Contract fixtures, not live model accuracy measurements. */
public class GeminiChapterOcrTest {
    @Test public void elevenPageFixturesPreserveScriptsAndLayout() throws Exception {
        String[] pages = {
                "NEED FOR FOOD\n\nAll living organisms need food.",
                "Functions of Food\n• Growth\n• Energy",
                "बीज पौधे का भाग है।",
                "विद्या ददाति विनयम्।",
                "अहं विद्यालयं गच्छामि।",
                "2 + 3 = 5",
                "H₂O → H₂ + O₂",
                "Name | Value\nSeed | 10",
                "Fig. 1.7 Seeds yielding oil",
                "Activity 1\nAim: To sprout seeds",
                "Paragraph one.\n\nSidebar: [unclear] label."
        };
        for (String page : pages) assertEquals(page, GeminiChapterOcr.validated("  " + page + "  "));
    }
    @Test public void emptyOrUnclearResponsesAreRejected() {
        for (String answer : new String[]{null, "", " ", "[unclear]", "---", "```text\nword"}) {
            try { GeminiChapterOcr.validated(answer); fail("invalid result accepted"); }
            catch (java.io.IOException expected) { }
        }
    }
    @Test public void temporaryFailuresCanBeRetried() {
        org.junit.Assert.assertTrue(GeminiChapterOcr.isTransient(new java.util.concurrent.TimeoutException()));
        org.junit.Assert.assertTrue(GeminiChapterOcr.isTransient(new java.io.IOException("connection reset")));
        org.junit.Assert.assertTrue(GeminiChapterOcr.isTransient(new RuntimeException("503 unavailable")));
        org.junit.Assert.assertFalse(GeminiChapterOcr.isTransient(new IllegalArgumentException("invalid request")));
        org.junit.Assert.assertFalse(GeminiChapterOcr.isTransient(new RuntimeException("403 access denied")));
    }
}
