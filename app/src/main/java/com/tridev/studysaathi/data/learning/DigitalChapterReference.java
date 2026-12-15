package com.tridev.studysaathi.data.learning;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.tridev.studysaathi.data.content.storage.DigitalChapterFiles;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterContentEntity;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterPageEntity;
import com.tridev.studysaathi.data.repository.SchoolBookChapterContentRepository;
import com.tridev.studysaathi.data.repository.SchoolBookChapterPageRepository;

import java.util.ArrayList;
import java.util.List;

/** Approved digital text used as grounding by the AI entry points. */
public final class DigitalChapterReference {
    private final List<ExactBookPageCitationBuilder.PageReference> pages;
    private final String chapterText;

    private DigitalChapterReference(List<ExactBookPageCitationBuilder.PageReference> pages,
                                    String chapterText) {
        this.pages = pages;
        this.chapterText = chapterText;
    }

    public interface Callback {
        void onLoaded(DigitalChapterReference reference);
        void onError(Exception error);
    }

    public static void load(Context context, long chapterRowId, Callback callback) {
        new SchoolBookChapterPageRepository(context).getApprovedPagesForChapter(
                chapterRowId, new SchoolBookChapterPageRepository.PagesCallback() {
                    @Override public void onSuccess(@NonNull List<SchoolBookChapterPageEntity> pages) {
                        List<ExactBookPageCitationBuilder.PageReference> readable = new ArrayList<>();
                        for (SchoolBookChapterPageEntity page : pages) {
                            ExactBookPageCitationBuilder.PageReference reference = fromPage(page);
                            if (!reference.getContent().isEmpty()) readable.add(reference);
                        }
                        if (!readable.isEmpty()) {
                            callback.onLoaded(new DigitalChapterReference(readable, ""));
                            return;
                        }
                        loadChapterText(context, chapterRowId, callback);
                    }

                    @Override public void onError(@NonNull Exception error) {
                        callback.onError(error);
                    }
                });
    }

    private static void loadChapterText(Context context, long chapterRowId, Callback callback) {
        new SchoolBookChapterContentRepository(context).getApprovedContentForChapter(
                chapterRowId, new SchoolBookChapterContentRepository.SingleContentCallback() {
                    @Override public void onSuccess(@Nullable SchoolBookChapterContentEntity content) {
                        callback.onLoaded(new DigitalChapterReference(new ArrayList<>(), chapterText(content)));
                    }

                    @Override public void onError(@NonNull Exception error) {
                        callback.onError(error);
                    }
                });
    }

    public static ExactBookPageCitationBuilder.PageReference fromPage(SchoolBookChapterPageEntity page) {
        return new ExactBookPageCitationBuilder.PageReference(page.getSourceDocumentPageNumber(),
                page.getPageTitle(), DigitalChapterFiles.readableText(page));
    }

    public static String chapterText(@Nullable SchoolBookChapterContentEntity content) {
        if (content == null) return "";
        StringBuilder text = new StringBuilder();
        for (String part : new String[]{content.getChapterIntroductionHindi(),
                content.getChapterIntroductionEnglish(), content.getDetailedExplanationHindi(),
                content.getDetailedExplanationEnglish(), content.getKeyPointsHindi(),
                content.getKeyPointsEnglish(), content.getWorkedExamplesHindi(),
                content.getWorkedExamplesEnglish(), content.getChapterSummaryHindi(),
                content.getChapterSummaryEnglish()}) {
            if (!part.trim().isEmpty()) text.append(part.trim()).append("\n\n");
        }
        return text.toString().trim();
    }

    public int getReadablePageCount() {
        return pages.size();
    }

    public boolean hasText() {
        return !pages.isEmpty() || !chapterText.isEmpty();
    }

    public String forQuestion(String question) {
        return forQuestion(question, pages, chapterText);
    }

    public static String forQuestion(String question,
                                     List<ExactBookPageCitationBuilder.PageReference> pages,
                                     String chapterText) {
        List<ExactBookPageCitationBuilder.PageReference> relevant =
                BookSemanticSearch.findRelevantPages(question, pages, 3);
        if (relevant.isEmpty()) {
            if (!chapterText.isEmpty()) return chapterText;
            relevant = pages.subList(0, Math.min(3, pages.size()));
        }
        StringBuilder reference = new StringBuilder(ExactBookPageCitationBuilder.build(relevant));
        for (ExactBookPageCitationBuilder.PageReference page : relevant) {
            if (page.getPageNumber() > 0) continue;
            String text = page.getContent();
            reference.append("\n\nApproved page text (printed page number unavailable):\n")
                    .append(text, 0, Math.min(2000, text.length()));
        }
        if (!chapterText.isEmpty()) reference.append("\n\n").append(chapterText);
        return reference.toString().trim();
    }
}
