package com.tridev.studysaathi;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import org.junit.Test;
import org.junit.runner.RunWith;
import static androidx.test.espresso.Espresso.*;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;

@RunWith(AndroidJUnit4.class)
public class SmartExamDialogRegressionTest {
    @Test public void selectingAndDismissingDropdownKeepsExamOpen() {
        try(ActivityScenario<SmartExamActivity> scenario=ActivityScenario.launch(SmartExamActivity.class)) {
            onView(withContentDescription("Duration: 15 min")).perform(click());
            onView(withContentDescription("20 min")).inRoot(isDialog()).perform(click());
            onView(withContentDescription("Duration: 20 min")).check(matches(isDisplayed()));
            onView(withContentDescription("Question format: Mixed")).perform(click());
            pressBack();
            onView(withText("Smart Exam")).check(matches(isDisplayed()));
            onView(withContentDescription("Questions: 10")).perform(click());
            onView(withText("Cancel")).inRoot(isDialog()).perform(click());
            onView(withContentDescription("Questions: 10")).check(matches(isDisplayed()));
            // Also exercises the shared Material widget style that caused title inflation errors.
            scenario.onActivity(a -> new MaterialAlertDialogBuilder(a).setTitle("Theme check")
                    .setMessage("Theme message").setPositiveButton("OK",null).show());
            onView(withText("Theme check")).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText("OK")).inRoot(isDialog()).perform(click());
        }
    }
}
