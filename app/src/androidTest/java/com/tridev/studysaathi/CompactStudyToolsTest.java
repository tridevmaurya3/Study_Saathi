package com.tridev.studysaathi;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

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
                tap("+ Add Doubt");
                tap("Subject: Select ⌄");
                tap("Science");
                onView(withHint("Write your question"))
                        .perform(replaceText("Why do shadows change size?"), closeSoftKeyboard());
                tap("Save Doubt");
                tap("Subject: All Subjects ⌄");
                tap("Science");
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
