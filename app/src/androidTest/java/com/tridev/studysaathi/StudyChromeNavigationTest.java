package com.tridev.studysaathi;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.junit.Assume.assumeTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.SystemClock;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextClock;

import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import com.google.firebase.auth.FirebaseAuth;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

@RunWith(AndroidJUnit4.class)
public class StudyChromeNavigationTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();

    @Test
    public void clockTicksAndStudentMenuReturnsFromSubjects() {
        try (ActivityScenario<DashboardActivity> scenario = ActivityScenario.launch(DashboardActivity.class)) {
            AtomicReference<String> initialTime = new AtomicReference<>();
            scenario.onActivity(activity -> {
                TextClock clock = activity.findViewById(R.id.dashboardClock);
                initialTime.set(clock.getText().toString());
            });
            SystemClock.sleep(1250);
            scenario.onActivity(activity -> {
                TextClock clock = activity.findViewById(R.id.dashboardClock);
                assertNotEquals(initialTime.get(), clock.getText().toString());
                assertTrue(activity.findViewById(R.id.cardDashboardMenu).performClick());
            });
            Activity dashboard = awaitResumed(DashboardActivity.class);
            awaitDrawer(dashboard, GravityCompat.START, true);
            instrumentation.runOnMainSync(() ->
                    assertTrue(dashboard.findViewById(R.id.buttonMenuSubjects).performClick()));

            Activity subjects = awaitResumed(SubjectsActivity.class);
            instrumentation.runOnMainSync(() -> {
                assertNotNull(subjects.findViewById(R.id.study_header_avatar));
                assertTrue(subjects.findViewById(R.id.buttonBack).performClick());
            });
            awaitResumed(DashboardActivity.class);
            scenario.onActivity(activity -> {
                assertNotNull(activity.findViewById(R.id.dashboardClock));
                assertTrue(activity.findViewById(R.id.study_header_avatar).performClick());
            });
            awaitDrawer(dashboard, GravityCompat.END, true);
            scenario.onActivity(activity -> activity.getOnBackPressedDispatcher().onBackPressed());
            awaitDrawer(dashboard, GravityCompat.END, false);
        }
    }

    @Test
    public void signedOutParentStillCannotOpenProtectedProfile() {
        assumeTrue(FirebaseAuth.getInstance().getCurrentUser() == null);
        try (ActivityScenario<ParentDashboardActivity> scenario =
                     ActivityScenario.launch(ParentDashboardActivity.class)) {
            scenario.onActivity(activity -> {
                assertNotNull(activity.findViewById(R.id.buttonParentMenu));
                assertNull(activity.findViewById(R.id.study_header_back));
                assertTrue((activity.getWindow().getAttributes().flags
                        & WindowManager.LayoutParams.FLAG_SECURE) != 0);
                assertTrue(activity.findViewById(R.id.study_header_avatar).performClick());
                DrawerLayout drawer = activity.findViewById(R.id.parentDashboardRoot);
                assertFalse(drawer.isDrawerVisible(GravityCompat.START));
            });
            awaitResumed(ParentDashboardActivity.class);
        }
    }

    private Activity awaitResumed(Class<? extends Activity> type) {
        return await(type.getSimpleName() + " in the foreground", type::isInstance);
    }

    private void awaitDrawer(Activity dashboard, int gravity, boolean visible) {
        await("drawer " + (visible ? "open" : "closed"), activity -> {
            if (activity != dashboard) return false;
            DrawerLayout drawer = activity.findViewById(R.id.dashboardRoot);
            return visible ? drawer.isDrawerOpen(gravity) : !drawer.isDrawerVisible(gravity);
        });
    }

    private Activity await(String description, Predicate<Activity> condition) {
        long deadline = SystemClock.uptimeMillis() + 20_000;
        AtomicReference<Activity> match = new AtomicReference<>();
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                for (Activity activity : ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(Stage.RESUMED)) {
                    if (condition.test(activity)) match.set(activity);
                }
            });
            if (match.get() != null) return match.get();
            SystemClock.sleep(100);
        }
        fail("Timed out waiting for " + description);
        throw new AssertionError(description);
    }
}
