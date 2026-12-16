package com.tridev.studysaathi;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.widget.Button;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.tridev.studysaathi.data.content.storage.ScanDraftStore;
import com.tridev.studysaathi.data.local.database.StudySaathiDatabase;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterEntity;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterPageEntity;
import com.tridev.studysaathi.data.local.entity.SchoolBookEntity;
import com.tridev.studysaathi.data.local.entity.SchoolCurriculumProfileEntity;
import com.tridev.studysaathi.data.local.entity.SchoolSubjectEntity;
import com.tridev.studysaathi.data.local.entity.StudentProfileEntity;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.action.ViewActions.click;

@RunWith(AndroidJUnit4.class)
public class ChapterScanImportTest {
    @Test public void resumesAndImportsIntoTheSelectedChapterOnly() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        StudySaathiDatabase db = StudySaathiDatabase.getInstance(context);
        StudentProfileEntity profile = new StudentProfileEntity();
        profile.setStudentName("Chapter scan test");
        long profileId = db.studentProfileDao().insertProfile(profile);
        try {
            SchoolCurriculumProfileEntity curriculum = new SchoolCurriculumProfileEntity();
            curriculum.setProfileId(profileId);
            curriculum.setCurriculumId(UUID.randomUUID().toString());
            db.schoolCurriculumProfileDao().insertCurriculumProfile(curriculum);
            SchoolSubjectEntity subject = new SchoolSubjectEntity();
            subject.setProfileId(profileId);
            subject.setSubjectId("sanskrit");
            subject.setSubjectNameEnglish("Sanskrit");
            long subjectId = db.schoolSubjectDao().insertSubject(subject);
            SchoolBookEntity book = new SchoolBookEntity();
            book.setBookId("test-book");
            book.setBookTitle("Sanskrit book");
            book.setSubjectRowId(subjectId);
            long bookId = db.schoolBookDao().insertBook(book);
            long otherId = insertChapter(db, bookId, "1").getChapterRowId();
            SchoolBookChapterEntity target = insertChapter(db, bookId, "2");
            long chapterId = target.getChapterRowId();
            ScanDraftStore draft = new ScanDraftStore(context.getNoBackupFilesDir(), bookId, chapterId);
            byte[] photo = chapterPhoto();
            draft.append(Arrays.asList(() -> new ByteArrayInputStream(photo),
                    () -> new ByteArrayInputStream(photo)));

            try (ActivityScenario<BookLearningImportActivity> screen = ActivityScenario.launch(
                    BookLearningImportActivity.createChapterIntent(context, bookId, target))) {
                AtomicBoolean clicked = new AtomicBoolean();
                long timeout = System.currentTimeMillis() + 25_000;
                while (!clicked.get() && System.currentTimeMillis() < timeout) {
                    screen.onActivity(activity -> {
                        Button start = activity.findViewById(R.id.startBookLearningImportButton);
                        if (start.isEnabled()) {
                            start.performClick();
                            clicked.set(true);
                        }
                    });
                    if (!clicked.get()) Thread.sleep(150);
                }
                assertTrue("The two saved pages should be available on launch", clicked.get());

                clickDialogOption("Existing chapter (add more pages)", 120_000);
                clickDialogOption(target.getChapterLabel() + " · " + target.getDisplayTitle(), 10_000);
                clickDialogOption("Save for review", 10_000);
                List<SchoolBookChapterPageEntity> pages = db.schoolBookChapterPageDao().getPagesForChapter(chapterId);
                timeout = System.currentTimeMillis() + 120_000;
                while (pages.size() < 2 && System.currentTimeMillis() < timeout) {
                    Thread.sleep(200);
                    pages = db.schoolBookChapterPageDao().getPagesForChapter(chapterId);
                }
                assertEquals(2, pages.size());
                assertTrue(db.schoolBookChapterPageDao().getPagesForChapter(otherId).isEmpty());
                assertEquals(1, pages.get(0).getSourceDocumentPageNumber());
                assertEquals(2, pages.get(1).getSourceDocumentPageNumber());
                // Finalized chapters must remain editable via explicit insert/append.
                for (SchoolBookChapterPageEntity page : pages) {
                    db.schoolBookChapterPageDao().updateParentApproval(page.getChapterPageRowId(), true, System.currentTimeMillis());
                }
                long oldFirst = pages.get(0).getChapterPageRowId();
                long oldSecond = pages.get(1).getChapterPageRowId();
                SchoolBookChapterPageEntity added = new SchoolBookChapterPageEntity();
                added.setExplanationEnglish("Missing page");
                java.util.concurrent.CountDownLatch saved = new java.util.concurrent.CountDownLatch(1);
                java.util.concurrent.atomic.AtomicReference<Exception> error = new java.util.concurrent.atomic.AtomicReference<>();
                new com.tridev.studysaathi.data.repository.SchoolBookChapterPageRepository(context)
                        .saveNewPagesForParentReview(chapterId, java.util.Collections.singletonList(added), oldSecond, false,
                                new com.tridev.studysaathi.data.repository.SchoolBookChapterPageRepository.SavePagesCallback() {
                                    @Override public void onSuccess(int count) { if (count != 1) error.set(new IllegalStateException("Wrong saved count")); saved.countDown(); }
                                    @Override public void onError(Exception exception) { error.set(exception); saved.countDown(); }
                                });
                assertTrue(saved.await(15, java.util.concurrent.TimeUnit.SECONDS));
                assertNull(error.get());
                pages = db.schoolBookChapterPageDao().getPagesForChapter(chapterId);
                assertEquals(3, pages.size());
                assertEquals(oldFirst, pages.get(0).getChapterPageRowId());
                assertEquals(oldSecond, pages.get(2).getChapterPageRowId());
                assertEquals(2, pages.get(1).getPageOrder());
                assertTrue(pages.get(0).isParentApproved());
                assertFalse(pages.get(1).isParentApproved());
                assertTrue(pages.get(2).isParentApproved());
                for (SchoolBookChapterPageEntity page : pages) {
                    String path = page.getPersistentPageImagePath();
                    if (!path.isEmpty()) new java.io.File(path).delete();
                }
            } finally {
                draft.clearIfUnchanged(draft.pages());
            }
        } finally {
            db.studentProfileDao().deleteProfileById(profileId);
        }
    }

    @Test public void fullBookShowsFiftySavedPagesAfterReopeningTheActivity() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        long bookId = Long.MAX_VALUE - 53;
        ScanDraftStore draft = new ScanDraftStore(context.getNoBackupFilesDir(), bookId, 0);
        byte[] photo = chapterPhoto();
        List<ScanDraftStore.PageSource> batch = new ArrayList<>();
        for (int i = 0; i < 10; i++) batch.add(() -> new ByteArrayInputStream(photo));
        try {
            for (int i = 0; i < 5; i++) draft.append(batch);
            for (int attempt = 0; attempt < 2; attempt++) {
                try (ActivityScenario<BookLearningImportActivity> screen = ActivityScenario.launch(
                        BookLearningImportActivity.createIntent(context, bookId, "Full book scan recovery"))) {
                    AtomicBoolean restored = new AtomicBoolean();
                    long timeout = System.currentTimeMillis() + 25_000;
                    while (!restored.get() && System.currentTimeMillis() < timeout) {
                        screen.onActivity(activity -> {
                            TextView status = activity.findViewById(R.id.bookScanDraftStatus);
                            Button process = activity.findViewById(R.id.startBookLearningImportButton);
                            restored.set(process.isEnabled()
                                    && status.getText().toString().startsWith(
                                            activity.getString(R.string.study_scan_resume, 50, 51))
                                    && process.getText().toString().equals(
                                            activity.getString(R.string.study_scan_process, 50)));
                        });
                        if (!restored.get()) Thread.sleep(150);
                    }
                    assertTrue("The activity should restore 50 pages and offer page 51", restored.get());
                }
            }
        } finally {
            draft.clearIfUnchanged(draft.pages());
        }
    }

    private static void clickDialogOption(String label, long timeoutMs) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            try {
                onView(withText(label)).inRoot(isDialog()).perform(click());
                return;
            } catch (androidx.test.espresso.NoMatchingViewException | androidx.test.espresso.NoMatchingRootException ignored) {
                Thread.sleep(250);
            }
        }
        fail("Dialog option not found: " + label);
    }

    private static SchoolBookChapterEntity insertChapter(StudySaathiDatabase db, long bookId, String number) {
        SchoolBookChapterEntity chapter = new SchoolBookChapterEntity();
        chapter.setBookRowId(bookId);
        chapter.setChapterId("chapter-" + number);
        chapter.setChapterNumber(number);
        chapter.setChapterTitleEnglish("Sanskrit Chapter " + number);
        chapter.setParentConfirmed(true);
        chapter.setChapterRowId(db.schoolBookChapterDao().insertChapter(chapter));
        return chapter;
    }

    private static byte[] chapterPhoto() {
        Bitmap image = Bitmap.createBitmap(1000, 400, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(image);
            canvas.drawColor(Color.WHITE);
            Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
            ink.setColor(Color.BLACK);
            ink.setTextSize(62);
            canvas.drawText("संस्कृत वर्णमाला", 70, 130, ink);
            canvas.drawText("Sanskrit alphabet", 70, 250, ink);
            ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
            assertTrue(image.compress(Bitmap.CompressFormat.JPEG, 95, jpeg));
            return jpeg.toByteArray();
        } finally {
            image.recycle();
        }
    }
}
