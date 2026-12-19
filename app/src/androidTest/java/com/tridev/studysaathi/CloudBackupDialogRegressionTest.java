package com.tridev.studysaathi;

import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class CloudBackupDialogRegressionTest {
    @Test public void firstReplaceAndRestoreDialogsInflateWithoutStartingBackupOnCancel() {
        try (ActivityScenario<CloudAccountActivity> scenario =
                     ActivityScenario.launch(CloudAccountActivity.class)) {
            AtomicInteger confirmed = new AtomicInteger();
            scenario.onActivity(activity -> {
                int[] titles = {R.string.cloud_backup_first_confirmation_title,
                        R.string.cloud_backup_replace_confirmation_title,
                        R.string.cloud_backup_restore_confirmation_title};
                int[] positive = {R.string.cloud_backup_upload_confirm,
                        R.string.cloud_backup_replace_confirm, R.string.cloud_backup_restore_confirm};
                for (int i = 0; i < titles.length; i++) {
                    AlertDialog dialog = CloudAccountActivity.createBackupConfirmation(
                            activity, titles[i], "Backup confirmation test", positive[i],
                            confirmed::incrementAndGet);
                    dialog.show();
                    assertTrue(dialog.isShowing());
                    assertNotNull(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
                    assertNotNull(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
                    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
                    dialog.dismiss();
                }
            });
            assertEquals(0, confirmed.get());
            scenario.onActivity(activity -> {
                AlertDialog dialog = CloudAccountActivity.createBackupConfirmation(
                        activity, R.string.cloud_backup_replace_confirmation_title,
                        activity.getString(R.string.cloud_backup_replace_confirmation_message, "test date"),
                        R.string.cloud_backup_replace_confirm, confirmed::incrementAndGet);
                dialog.show();
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            });
            // Drain the main thread's dialog button message.
            scenario.onActivity(activity -> assertEquals(1, confirmed.get()));
        }
    }
}
