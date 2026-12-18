package com.tridev.studysaathi.data.content.storage;

import android.content.Context;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.HashSet;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterPageEntity;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterContentEntity;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterEntity;
import com.tridev.studysaathi.data.local.entity.SchoolBookEntity;
import com.tridev.studysaathi.data.local.database.StudySaathiDatabase;
import com.tridev.studysaathi.ui.ScanPageUi;

/** Local payload bytes, not database overhead or network usage. */
public final class MaterialStorageSummary {
    private long scans, digital;
    private int scanCount, digitalCount, missingImages;
    private final HashSet<String> paths = new HashSet<>();
    public static long textBytes(String... fields) {
        long total=0;
        for (String field:fields) if (field!=null && !field.trim().isEmpty() && !"[]".equals(field)) total+=field.getBytes(StandardCharsets.UTF_8).length;
        return total;
    }
    public static long scanBytes(SchoolBookChapterPageEntity page) {
        File file = new File(page.getPersistentPageImagePath());
        return file.isFile() ? file.length() : -1;
    }
    public static long digitalBytes(SchoolBookChapterPageEntity p) {
        File figure = new File(p.getPersistentPageImagePath()+".diagram.jpg");
        return textBytes(p.getPageTitle(), p.getRawOcrText(), p.getIntroductionEnglish(),
                p.getIntroductionHindi(), p.getExplanationEnglish(), p.getExplanationHindi(),
                p.getKeyPointsEnglish(), p.getKeyPointsHindi(), p.getExamplesEnglish(),
                p.getExamplesHindi(), p.getSummaryEnglish(), p.getSummaryHindi(), p.getExercisesJson())
                + (figure.isFile()?figure.length():0);
    }
    public static String pageLabel(SchoolBookChapterPageEntity p) {
        return "Scanned: "+ScanPageUi.size(scanBytes(p))+"  ·  Digital: "+ScanPageUi.size(digitalBytes(p));
    }
    public static MaterialStorageSummary pages(List<SchoolBookChapterPageEntity> pages) {
        MaterialStorageSummary summary=new MaterialStorageSummary();
        summary.addPages(pages);
        return summary;
    }
    private void addPages(List<SchoolBookChapterPageEntity> pages) {
        for(SchoolBookChapterPageEntity page:pages) {
            String path=page.getPersistentPageImagePath();
            if(!path.isEmpty() && paths.add(path)) {
                long bytes=scanBytes(page); if(bytes>=0){ scans+=bytes; scanCount++; } else missingImages++;
            }
            if(path.isEmpty() && !page.getRawOcrText().trim().isEmpty()) missingImages++;
            long bytes=digitalBytes(page); if(bytes>0){digital+=bytes;digitalCount++;}
        }
    }
    private void addText(SchoolBookChapterContentEntity p) {
        if(p==null)return;
        digital+=textBytes(p.getChapterIntroductionEnglish(),p.getChapterIntroductionHindi(),
                p.getDetailedExplanationEnglish(),p.getDetailedExplanationHindi(),p.getKeyPointsEnglish(),
                p.getKeyPointsHindi(),p.getImportantTermsEnglish(),p.getImportantTermsHindi(),
                p.getWorkedExamplesEnglish(),p.getWorkedExamplesHindi(),p.getRealLifeExamplesEnglish(),
                p.getRealLifeExamplesHindi(),p.getCommonMistakesEnglish(),p.getCommonMistakesHindi(),
                p.getChapterSummaryEnglish(),p.getChapterSummaryHindi(),p.getPracticeQuestionsJson(),
                p.getSourcePageReferencesJson());
    }
    public static MaterialStorageSummary chapter(Context context,long chapterId) {
        StudySaathiDatabase db=StudySaathiDatabase.getInstance(context.getApplicationContext());
        MaterialStorageSummary result=pages(db.schoolBookChapterPageDao().getPagesForChapter(chapterId));
        result.addText(db.schoolBookChapterContentDao().getContentForChapter(chapterId));
        return result;
    }
    public static MaterialStorageSummary subject(Context context,long subjectId) {
        StudySaathiDatabase db=StudySaathiDatabase.getInstance(context.getApplicationContext());
        MaterialStorageSummary result=new MaterialStorageSummary();
        for(SchoolBookEntity book:db.schoolBookDao().getBooksForSubject(subjectId)) {
            for(SchoolBookChapterEntity chapter:db.schoolBookChapterDao().getChaptersForBook(book.getBookRowId())) {
                result.addPages(db.schoolBookChapterPageDao().getPagesForChapter(chapter.getChapterRowId()));
                result.addText(db.schoolBookChapterContentDao().getContentForChapter(chapter.getChapterRowId()));
            }
        }
        return result;
    }
    public boolean hasMissingOriginals(){return missingImages>0;}
    public String label() {
        return "Scanned: "+ScanPageUi.size(scans)+" ("+scanCount+" pages)"
                +(missingImages>0?" · "+missingImages+" missing originals":"")
                +"\nDigital: "+ScanPageUi.size(digital)+" ("+digitalCount+" pages)";
    }
}

