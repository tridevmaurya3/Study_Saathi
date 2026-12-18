package com.tridev.studysaathi.data.learning;

import com.tridev.studysaathi.data.local.entity.SchoolBookChapterContentEntity;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterPageEntity;
import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class SmartLessonSourceTest {
    private SchoolBookChapterPageEntity page(int number, String text, boolean approved) {
        SchoolBookChapterPageEntity p = new SchoolBookChapterPageEntity();
        p.setPageOrder(1);
        p.setSourceDocumentPageNumber(number);
        p.setRawOcrText(text);
        p.setParentApproved(approved);
        return p;
    }

    @Test public void approvedOcrOnlyPageIsReadableAndCited() {
        SmartLessonSource s = SmartLessonSource.resolve(
                Collections.singletonList(page(12, "गुरुः शिष्यम् पाठयति", true)), null);
        assertEquals(SmartLessonSource.Status.AVAILABLE, s.status);
        assertEquals(1, s.approvedPageCount);
        assertTrue(s.savedText.contains("गुरुः"));
        assertTrue(s.referenceFor("गुरुः").contains("page=1"));
    }

    @Test public void approvedReadingPageKeepsOriginalScanPath() {
        SchoolBookChapterPageEntity p=page(1,"Approved example",true);
        p.setPersistentPageImagePath("/saved/figure.jpg");
        SmartLessonSource s=SmartLessonSource.resolve(Collections.singletonList(p),null);
        assertEquals("/saved/figure.jpg", s.readingPages.get(0).scanPath);
    }

    @Test public void pendingPageNeverLeaksToChildOrAi() {
        SmartLessonSource s = SmartLessonSource.resolve(
                Collections.singletonList(page(19, "PRIVATE DRAFT", false)), null);
        assertEquals(SmartLessonSource.Status.APPROVAL_PENDING, s.status);
        assertEquals(0, s.approvedPageCount);
        assertFalse(s.savedText.contains("PRIVATE DRAFT"));
        assertEquals("", s.referenceFor("PRIVATE"));
    }

    @Test public void unverifiedPrintedNumberUsesSavedPageOrder() {
        SmartLessonSource s = SmartLessonSource.resolve(
                Collections.singletonList(page(0, "वन्दना", true)), null);
        assertTrue(s.referenceFor("वन्दना").contains("वन्दना"));
        assertTrue(s.referenceFor("वन्दना").contains("page=1"));
        assertTrue(s.savedText.contains("printed page not verified"));
    }

    @Test public void imageOnlyAndEmptyAreSeparateStates() {
        SchoolBookChapterPageEntity p = page(1, "", true);
        p.setPersistentPageImagePath("/saved/page.jpg");
        SmartLessonSource s = SmartLessonSource.resolve(Collections.singletonList(p), null);
        assertEquals(SmartLessonSource.Status.OCR_PENDING, s.status);
        assertEquals(1, s.approvedPageCount);
        assertFalse(s.hasReadableText());
        assertEquals(SmartLessonSource.Status.EMPTY,
                SmartLessonSource.resolve(Collections.emptyList(), null).status);
    }

    @Test public void mixedPagesOnlyIncludeApprovedEvidence() {
        SmartLessonSource s = SmartLessonSource.resolve(Arrays.asList(
                page(1, "वन्दना", true), page(2, "PRIVATE DRAFT", false)), null);
        assertEquals(1, s.pendingCount);
        assertEquals(1, s.approvedPageCount);
        assertFalse(s.referenceFor("PRIVATE DRAFT").contains("PRIVATE DRAFT"));
    }

    @Test public void repeatedBatchIndicesUseUniqueSavedPositions() {
        SchoolBookChapterPageEntity first = page(1, "first", true);
        SchoolBookChapterPageEntity second = page(1, "second", true);
        second.setPageOrder(2);
        SmartLessonSource s = SmartLessonSource.resolve(Arrays.asList(first, second), null);
        assertTrue(s.referenceFor("second").contains("page=2"));
        assertFalse(s.referenceFor("second").contains("page=1"));
    }

    @Test public void twentySavedPagesRemainAvailableAndReferenceIsBounded() {
        java.util.ArrayList<SchoolBookChapterPageEntity> pages = new java.util.ArrayList<>();
        for (int i = 1; i <= 20; i++) {
            SchoolBookChapterPageEntity p = page(i, "पाठ " + i, true);
            p.setPageOrder(i);
            pages.add(p);
        }
        SmartLessonSource s = SmartLessonSource.resolve(pages, null);
        assertEquals(20, s.approvedPageCount);
        assertTrue(s.savedText.contains("Saved chapter page 20"));
        assertTrue(s.referenceFor("पाठ").length() <= 12000);
    }

    @Test public void separateApprovedLessonRemainsAvailableWithoutPages() {
        SchoolBookChapterContentEntity summary = new SchoolBookChapterContentEntity();
        summary.setChapterIntroductionHindi("वन्दना का अर्थ");
        summary.setParentApproved(true);
        summary.setReviewStatus(SchoolBookChapterContentEntity.REVIEW_STATUS_APPROVED);
        SmartLessonSource s = SmartLessonSource.resolve(Collections.emptyList(), summary);
        assertEquals(SmartLessonSource.Status.AVAILABLE, s.status);
        assertTrue(s.hasReadableText());
        assertTrue(s.referenceFor("वन्दना").contains("वन्दना"));
    }
}

