package com.tridev.studysaathi.data.learning;

import com.tridev.studysaathi.data.local.entity.SchoolBookChapterContentEntity;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterPageEntity;
import com.tridev.studysaathi.data.content.storage.DigitalChapterFiles;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** One approval-aware snapshot for the Smart Lesson screen and its AI review. */
public final class SmartLessonSource {
    public enum Status { AVAILABLE, OCR_PENDING, APPROVAL_PENDING, EMPTY }

    public final Status status;
    public final int approvedPageCount;
    public final int pendingCount;
    public final SchoolBookChapterContentEntity approvedSummary;
    public final String savedText;
    public final List<ReadingPage> readingPages;
    public static final class ReadingPage {
        public final int order;
        public final String text;
        public final String scanPath;
        ReadingPage(int order, String text, String scanPath) { this.order = order; this.text = text; this.scanPath=scanPath; }
    }
    private final List<ExactBookPageCitationBuilder.PageReference> references;

    private SmartLessonSource(Status status, int approvedPageCount, int pendingCount,
                              SchoolBookChapterContentEntity approvedSummary, String savedText,
                              List<ExactBookPageCitationBuilder.PageReference> references, List<ReadingPage> readingPages) {
        this.status = status;
        this.approvedPageCount = approvedPageCount;
        this.pendingCount = pendingCount;
        this.approvedSummary = approvedSummary;
        this.savedText = savedText;
        this.readingPages = Collections.unmodifiableList(new ArrayList<>(readingPages));
        this.references = Collections.unmodifiableList(new ArrayList<>(references));
    }

    public static SmartLessonSource resolve(List<SchoolBookChapterPageEntity> pages,
                                            SchoolBookChapterContentEntity summary) {
        SchoolBookChapterContentEntity approved =
                summary != null && summary.isReadyForChildMode() ? summary : null;
        int available = 0, pending = summary != null && approved == null ? 1 : 0;
        boolean hasApprovedRecord = false;
        StringBuilder text = new StringBuilder();
        List<ExactBookPageCitationBuilder.PageReference> refs = new ArrayList<>();
        List<ReadingPage> readingPages = new ArrayList<>();
        for (SchoolBookChapterPageEntity page : pages) {
            if (!page.isParentApproved()) {
                pending++;
                continue;
            }
            hasApprovedRecord = true;
            if (!page.isReadyForChildMode()) continue;
            available++;
            String readable = DigitalChapterFiles.readableText(page).trim();
            if (readable.isEmpty()) continue;
            refs.add(DigitalChapterReference.fromPage(page));
            readingPages.add(new ReadingPage(page.getPageOrder(), readable, page.getPersistentPageImagePath()));
            if (text.length() < 24000) {
                String label = "Saved chapter page " + page.getPageOrder()
                        + " (printed page not verified)";
                text.append(label).append("\n");
                int free = Math.max(0, 24000 - text.length());
                int end = Math.min(free, readable.length());
                if (end > 0 && Character.isHighSurrogate(readable.charAt(end - 1))) end--;
                text.append(readable, 0, end).append("\n\n");
            }
        }
        Status state = approved != null || !refs.isEmpty() ? Status.AVAILABLE
                : hasApprovedRecord ? Status.OCR_PENDING
                : pending > 0 ? Status.APPROVAL_PENDING : Status.EMPTY;
        return new SmartLessonSource(state, available, pending, approved, text.toString().trim(), refs, readingPages);
    }

    public boolean hasReadableText() {
        return approvedSummary != null || !references.isEmpty();
    }

    public String referenceFor(String question) {
        return DigitalChapterReference.forQuestion(question, references,
                DigitalChapterReference.chapterText(approvedSummary));
    }
}

