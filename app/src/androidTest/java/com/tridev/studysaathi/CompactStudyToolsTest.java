package com.tridev.studysaathi;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.google.android.material.button.MaterialButton;
import static org.junit.Assert.*;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.tridev.studysaathi.data.local.database.StudySaathiDatabase;
import com.tridev.studysaathi.data.local.entity.SchoolSubjectEntity;
import com.tridev.studysaathi.data.local.entity.StudentProfileEntity;

import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withHint;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.RootMatchers.isPlatformPopup;

@RunWith(AndroidJUnit4.class)
public class CompactStudyToolsTest {
    @Test public void doubtBoxSavesFiltersAndReopensAQuestion() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        StudySaathiDatabase db = StudySaathiDatabase.getInstance(context);
        StudentProfileEntity profile = new StudentProfileEntity();
        profile.setStudentName("Doubt Box test");
        profile.setActive(false);
        long profileId = db.studentProfileDao().insertProfile(profile);
        StudentProfileEntity previous = db.studentProfileDao().getActiveProfile();
        try {
            db.studentProfileDao().deactivateAllProfiles();
            db.studentProfileDao().activateProfile(profileId, System.currentTimeMillis());

            SchoolSubjectEntity subject = new SchoolSubjectEntity();
            subject.setProfileId(profileId);
            subject.setSubjectId("science");
            subject.setSubjectNameEnglish("Science");
            subject.setEnabled(true);
            db.schoolSubjectDao().insertSubject(subject);

            try (ActivityScenario<DoubtBoxActivity> scenario =
                         ActivityScenario.launch(DoubtBoxActivity.class)) {
                awaitDoubtBoxReady();
                onView(withContentDescription("Subject: All Subjects")).check((view, error) -> {
                    if (error != null) throw error;
                    assertTrue(view instanceof CompactStudyToolActivity.DropdownField);
                    LinearLayout row = (LinearLayout) view.getParent();
                    assertEquals(2, row.getChildCount());
                    assertEquals(1f, ((LinearLayout.LayoutParams) view.getLayoutParams()).weight, 0f);
                });
                tap("+ Add Doubt");
                onView(withContentDescription("Subject: Select")).perform(click());
                onView(withText("Science")).inRoot(isPlatformPopup()).perform(click());
                onView(withHint("Write your question"))
                        .perform(replaceText("Why do shadows change size?"), closeSoftKeyboard());
                tap("Save Doubt");
                onView(withContentDescription("Subject: All Subjects")).perform(click());
                onView(withText("Science")).inRoot(isPlatformPopup()).perform(click());
                tap("Mark Solved");
                tap("Solved");
                onView(withText("Why do shadows change size?")).check(matches(isDisplayed()));
                scenario.recreate();
                awaitDoubtBoxReady();
                tap("Solved");
                onView(withText("Why do shadows change size?")).check(matches(isDisplayed()));
                tap("Reopen");
                tap("Open");
                onView(withText("Why do shadows change size?")).check(matches(isDisplayed()));
            }
        } finally {
            db.studentProfileDao().deleteProfileById(profileId);
            if (previous != null && previous.getProfileId() != profileId) {
                db.studentProfileDao().activateProfile(previous.getProfileId(), System.currentTimeMillis());
            }
            context.getSharedPreferences("student_doubts", Context.MODE_PRIVATE)
                    .edit().remove("profile_" + profileId).commit();
        }
    }

    @Test public void focusTimerSavesSettingsAndRestoresRunningSession() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences prefs = context.getSharedPreferences(FocusTimerReminderReceiver.PREFS,
                Context.MODE_PRIVATE);
        prefs.edit().clear().putBoolean("asked_notifications", true).commit();
        try (ActivityScenario<FocusTimerActivity> scenario =
                     ActivityScenario.launch(FocusTimerActivity.class)) {
            onView(withText("Start")).check((view, error) -> {
                if (error != null) throw error;
                LinearLayout row = (LinearLayout) view.getParent();
                assertEquals(3, row.getChildCount());
                String[] labels = {"Start", "Reset", "Settings"};
                int[] fills = {R.color.ss_green_soft, R.color.ss_red_soft, R.color.ss_purple_soft};
                for (int i = 0; i < labels.length; i++) {
                    MaterialButton button = (MaterialButton) row.getChildAt(i);
                    assertEquals(labels[i], button.getText().toString());
                    assertEquals(View.VISIBLE, button.getVisibility());
                    assertEquals(1f, ((LinearLayout.LayoutParams) button.getLayoutParams()).weight, 0f);
                    assertEquals(context.getColor(fills[i]), button.getBackgroundTintList().getDefaultColor());
                }
            });
            tap("Settings");
            tap("Break duration: 5 min ⌄");
            tap("3 min");
            tap("Sound");
            tap("Save");
            tap("Break");
            onView(withText("03:00")).check(matches(isDisplayed()));
            tap("Start");
            scenario.recreate();
            onView(withText("Pause")).check(matches(isDisplayed()));
            SystemClock.sleep(1000);
            tap("Pause");
            tap("Resume");
            onView(withText("Reset")).perform(scrollTo(), click());
            onView(withText("03:00")).check(matches(isDisplayed()));
        } finally {
            FocusTimerReminderReceiver.cancel(context);
            prefs.edit().clear().commit();
        }
    }

    @Test public void learningProgressMetricsUseCompactCenteredCards() {
        try (ActivityScenario<LearningProgressActivity> scenario =
                     ActivityScenario.launch(LearningProgressActivity.class)) {
            scenario.onActivity(activity -> {
                int[] ids = {R.id.textCompletedLessonsValue, R.id.textRevisionCountValue,
                        R.id.textQuizAttemptsValue, R.id.textAverageScoreValue, R.id.textBestScoreValue};
                for (int id : ids) {
                    TextView value = activity.findViewById(id);
                    LinearLayout group = (LinearLayout) value.getParent();
                    TextView label = (TextView) group.getChildAt(1);
                    assertEquals(Gravity.CENTER, group.getGravity());
                    assertEquals(Gravity.CENTER, value.getGravity());
                    assertEquals(Gravity.CENTER, label.getGravity());
                    assertEquals(Math.round(68 * activity.getResources().getDisplayMetrics().density),
                            group.getMinimumHeight());
                }
            });
        }
    }

    private static void awaitDoubtBoxReady() {
        long timeout = SystemClock.elapsedRealtime() + 5000;
        while (true) {
            try {
                onView(withText("+ Add Doubt")).check(matches(isEnabled()));
                return;
            } catch (AssertionError error) {
                if (SystemClock.elapsedRealtime() >= timeout) throw error;
                SystemClock.sleep(50);
            }
        }
    }

    private static void tap(String text) {
        onView(withText(text)).perform(click());
    }
}

