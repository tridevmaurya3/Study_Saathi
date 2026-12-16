package com.tridev.studysaathi;

import android.os.SystemClock;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.tridev.studysaathi.data.local.entity.StudentProfileEntity;

import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ProfileDrawerSwitcherTest {
    @Test public void profileDetailsDoNotRepeatClassAndGrade() {
        StudentProfileEntity student = new StudentProfileEntity();
        student.setEducationBoard("CBSE");
        student.setStudentClass("Class 6");
        student.setStudyMedium("English Medium");
        assertEquals("CBSE • Class 6 • English Medium", DashboardActivity.drawerProfileDetails(student));
        assertEquals("trd•••@gmail.com", DashboardActivity.maskCloudEmail("trdkmr@gmail.com"));
    }

    @Test public void accountDropdownTogglesWithoutSigningOut() {
        try (ActivityScenario<DashboardActivity> scenario = ActivityScenario.launch(DashboardActivity.class)) {
            scenario.onActivity(activity -> {
                activity.openProfileDrawer();
                View trigger = activity.findViewById(R.id.buttonDrawerSwitchAccount);
                LinearLayout accounts = activity.findViewById(R.id.listDrawerAccounts);
                assertEquals(View.GONE, accounts.getVisibility());
                assertTrue(trigger.performClick());
                assertEquals(View.VISIBLE, accounts.getVisibility());
                assertEquals(2, accounts.getChildCount());
                assertEquals(View.GONE, activity.findViewById(R.id.listDrawerStudents).getVisibility());
                assertTrue(trigger.performClick());
                assertEquals(View.GONE, accounts.getVisibility());
                assertTrue(activity.findViewById(R.id.buttonDrawerEditPhoto).hasOnClickListeners());
                assertNotNull(activity.findViewById(R.id.imageDrawerProfilePhoto));
            });
        }
    }

    @Test public void studentDropdownUsesSavedProfilesAndClosesAccountDropdown() {
        try (ActivityScenario<DashboardActivity> scenario = ActivityScenario.launch(DashboardActivity.class)) {
            // Wait for the asynchronous local profile query, without changing any user data.
            SystemClock.sleep(1500);
            scenario.onActivity(activity -> {
                activity.openProfileDrawer();
                View student = activity.findViewById(R.id.buttonDrawerSwitchStudent);
                org.junit.Assume.assumeTrue(student.getVisibility() == View.VISIBLE && student.isEnabled());
                activity.findViewById(R.id.buttonDrawerSwitchAccount).performClick();
                student.performClick();
                assertEquals(View.GONE, activity.findViewById(R.id.listDrawerAccounts).getVisibility());
                LinearLayout students = activity.findViewById(R.id.listDrawerStudents);
                assertEquals(View.VISIBLE, students.getVisibility());
                assertTrue(students.getChildCount() >= 3);
                assertTrue(students.getChildAt(0) instanceof TextView);
                student.performClick();
                assertEquals(View.GONE, students.getVisibility());
            });
        }
    }
}
