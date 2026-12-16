package com.tridev.studysaathi;

import android.view.View;
import android.widget.LinearLayout;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.button.MaterialButton;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class CloudAccountCompactUiTest {
    @Test public void actionPairsAndDetailsRemainAvailable() {
        try (ActivityScenario<CloudAccountActivity> scenario =
                     ActivityScenario.launch(CloudAccountActivity.class)) {
            scenario.onActivity(activity -> {
                assertActionPair(activity, R.id.buttonCloudRefreshAccount, R.id.buttonCloudSignOut);
                assertActionPair(activity, R.id.buttonCloudRefreshBackup, R.id.buttonCloudDiagnostics);
                assertDetailsToggle(activity, R.id.buttonCloudAccountDetails, R.id.textCloudAccountUid);
                assertDetailsToggle(activity, R.id.buttonCloudBackupDetails, R.id.textCloudBackupId);
                for (int id : new int[]{R.id.buttonCloudUploadBackup, R.id.buttonCloudRestoreBackup,
                        R.id.buttonDeleteCloudBackup, R.id.buttonDeleteAccount}) {
                    assertTrue(activity.findViewById(id).hasOnClickListeners());
                }
            });
        }
    }

    private void assertActionPair(CloudAccountActivity activity, int leftId, int rightId) {
        MaterialButton left = activity.findViewById(leftId);
        MaterialButton right = activity.findViewById(rightId);
        assertSame(left.getParent(), right.getParent());
        assertEquals(LinearLayout.HORIZONTAL, ((LinearLayout) left.getParent()).getOrientation());
        assertEquals(1f, ((LinearLayout.LayoutParams) left.getLayoutParams()).weight, 0f);
        assertEquals(1f, ((LinearLayout.LayoutParams) right.getLayoutParams()).weight, 0f);
        assertTrue(left.hasOnClickListeners());
        assertTrue(right.hasOnClickListeners());
    }

    private void assertDetailsToggle(CloudAccountActivity activity, int buttonId, int detailsId) {
        MaterialButton button = activity.findViewById(buttonId);
        View details = activity.findViewById(detailsId);
        assertEquals(View.GONE, details.getVisibility());
        assertTrue(button.performClick());
        assertEquals(View.VISIBLE, details.getVisibility());
        assertTrue(button.performClick());
        assertEquals(View.GONE, details.getVisibility());
    }
}
