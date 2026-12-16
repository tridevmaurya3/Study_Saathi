package com.tridev.studysaathi.data.learning;

import org.junit.Test;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public class DigitalChapterReferenceTest {
    private final List<ExactBookPageCitationBuilder.PageReference> pages = Arrays.asList(
            new ExactBookPageCitationBuilder.PageReference(11, "भिन्न", "अंश हर"),
            new ExactBookPageCitationBuilder.PageReference(12, "गुरुः", "गुरुः शिष्यम् पाठयति"),
            new ExactBookPageCitationBuilder.PageReference(13, "नील", "नील कमल"),
            new ExactBookPageCitationBuilder.PageReference(14, "नल", "नल से जल"));

    @Test public void vagueFollowupReusesPreviousRelevantPage() {
        String ref = DigitalChapterReference.forQuestion("इसके उदाहरण दो", "गुरुः", pages, "");
        assertTrue(ref.contains("page=12"));
        assertFalse(ref.contains("page=11"));
    }

    @Test public void currentExplicitTopicWinsOverPreviousTopic() {
        String ref = DigitalChapterReference.forQuestion("नील", "गुरुः", pages, "");
        assertTrue(ref.contains("page=13"));
        assertFalse(ref.contains("page=12"));
    }

    @Test public void unnumberedRelevantPageRemainsTextButNeverInventsCitation() {
        String ref = DigitalChapterReference.forQuestion("गुरुः", "", Arrays.asList(
                new ExactBookPageCitationBuilder.PageReference(0, "गुरुः", "गुरुः शिष्यम् पाठयति")), "");
        assertTrue(ref.contains("गुरुः"));
        assertFalse(ref.contains("[[VERIFIED_BOOK_PAGE"));
    }

    @Test public void longChapterReferenceIsBounded() {
        StringBuilder chapter = new StringBuilder();
        for (int i = 0; i < 5000; i++) chapter.append("पाठ ");
        assertTrue(DigitalChapterReference.forQuestion("पाठ", "", pages, chapter.toString()).length() <= 12000);
    }
}
