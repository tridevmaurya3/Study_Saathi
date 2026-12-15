package com.tridev.studysaathi;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import android.widget.EditText;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowCompat;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.tridev.studysaathi.data.local.database.StudySaathiDatabase;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterEntity;
import com.tridev.studysaathi.data.local.entity.SchoolBookEntity;
import com.tridev.studysaathi.data.local.entity.SchoolCurriculumProfileEntity;
import com.tridev.studysaathi.data.local.entity.SchoolSubjectEntity;
import com.tridev.studysaathi.data.local.entity.StudentProfileEntity;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ChapterEditTest {
    @Test public void editsBothLearningFieldsWithKeyboardAndKeepsSyncIdentity() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        StudySaathiDatabase db = StudySaathiDatabase.getInstance(context);
        StudentProfileEntity profile = new StudentProfileEntity();
        profile.setStudentName("Chapter edit test");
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
            book.setBookId("chapter-edit-test");
            book.setBookTitle("Sanskrit book");
            book.setSubjectRowId(subjectId);
            long bookId = db.schoolBookDao().insertBook(book);

            SchoolBookChapterEntity chapter = new SchoolBookChapterEntity();
            chapter.setBookRowId(bookId);
            chapter.setChapterId("test-chapter");
            chapter.setChapterNumber("1");
            chapter.setChapterTitleEnglish("Sanskrit Alphabet");
            chapter.setStartPageNumber(4);
            chapter.setEndPageNumber(5);
            long chapterId = db.schoolBookChapterDao().insertChapter(chapter);
            String originalSyncId = chapterSyncId(db, chapterId);

            Intent intent = new Intent(context, ManualSchoolBookChapterActivity.class)
                    .putExtra(ManualSchoolBookChapterActivity.EXTRA_BOOK_ROW_ID, bookId)
                    .putExtra(ManualSchoolBookChapterActivity.EXTRA_CHAPTER_ROW_ID, chapterId);
            String objectives = "स्वर और व्यंजन की पहचान करें।";
            String topics = "स्वर\nव्यंजन";
            try (ActivityScenario<ManualSchoolBookChapterActivity> scenario =
                         ActivityScenario.launchActivityForResult(intent)) {
                await(scenario, activity -> {
                    EditText title = activity.findViewById(R.id.chapterTitleEnglishEditText);
                    return "Sanskrit Alphabet".contentEquals(title.getText());
                });
                editWithKeyboard(scenario, R.id.learningObjectivesEditText, objectives);
                editWithKeyboard(scenario, R.id.importantTopicsEditText, topics);
                onView(withId(R.id.saveChapterButton)).perform(click());
                assertEquals(Activity.RESULT_OK, scenario.getResult().getResultCode());
            }

            try (var row = db.getOpenHelper().getReadableDatabase().query(
                    "SELECT learning_objectives, important_topics FROM school_book_chapters "
                            + "WHERE chapter_row_id=?", new Object[]{chapterId})) {
                assertTrue(row.moveToFirst());
                assertEquals(objectives, row.getString(0));
                assertEquals(topics, row.getString(1));
            }
            assertEquals(originalSyncId, chapterSyncId(db, chapterId));
        } finally {
            db.getOpenHelper().getWritableDatabase().execSQL(
                    "DELETE FROM student_profiles WHERE profile_id=?", new Object[]{profileId});
        }
    }

    private static String chapterSyncId(StudySaathiDatabase db, long id) {
        try (var mapping = db.getOpenHelper().getReadableDatabase().query(
                "SELECT sync_id FROM family_sync_record_map WHERE table_name='school_book_chapters' "
                        + "AND local_id=?", new Object[]{Long.toString(id)})) {
            assertTrue(mapping.moveToFirst());
            String syncId = mapping.getString(0);
            assertFalse(mapping.moveToNext());
            return syncId;
        }
    }

    private static void editWithKeyboard(ActivityScenario<ManualSchoolBookChapterActivity> scenario,
                                         int id, String value) {
        scenario.onActivity(activity -> {
            View field = activity.findViewById(id);
            assertTrue(field.requestFocus());
            WindowCompat.getInsetsController(activity.getWindow(), field)
                    .show(WindowInsetsCompat.Type.ime());
        });
        await(scenario, activity -> {
            View field = activity.findViewById(id);
            WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(field);
            return insets != null && insets.isVisible(WindowInsetsCompat.Type.ime())
                    && fullyVisible(field) && fullyVisible(activity.findViewById(R.id.saveChapterButton));
        });
        onView(withId(id)).perform(replaceText(value));
    }

    private static boolean fullyVisible(View view) {
        Rect visible = new Rect();
        return view.getGlobalVisibleRect(visible) && visible.height() >= view.getHeight();
    }

    private static void await(ActivityScenario<ManualSchoolBookChapterActivity> scenario,
                              java.util.function.Predicate<ManualSchoolBookChapterActivity> ready) {
        long deadline = SystemClock.elapsedRealtime() + 10_000;
        AtomicBoolean satisfied = new AtomicBoolean();
        do {
            scenario.onActivity(activity -> satisfied.set(ready.test(activity)));
            if (satisfied.get()) return;
            SystemClock.sleep(100);
        } while (SystemClock.elapsedRealtime() < deadline);
        fail("Chapter form or keyboard did not reach the expected state.");
    }
}
