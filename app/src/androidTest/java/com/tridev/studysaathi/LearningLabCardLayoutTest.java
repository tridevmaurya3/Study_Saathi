package com.tridev.studysaathi;

import android.view.Gravity;
import android.widget.LinearLayout;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.button.MaterialButton;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LearningLabCardLayoutTest {
    @Test public void tenLaunchCardsArePairedAndRemainClickable() {
        int[][] ids = {
                {R.id.buttonLabRevision, R.id.buttonLabMockExam},
                {R.id.buttonLabFlashcards, R.id.buttonLabMistakes},
                {R.id.buttonLabWhiteboard, R.id.buttonLabOffline},
                {R.id.buttonLabOnboarding, R.id.buttonLabReminders},
                {R.id.buttonLabAchievements, R.id.buttonLabParentReport}
        };
        int[][] fills = {
                {R.color.ss_yellow_soft, R.color.ss_red_soft},
                {R.color.ss_blue_soft, R.color.ss_red_soft},
                {R.color.ss_green_soft, R.color.ss_teal_soft},
                {R.color.ss_purple_soft, R.color.ss_yellow_soft},
                {R.color.ss_blue_soft, R.color.ss_green_soft}
        };
        try (ActivityScenario<LearningLabActivity> scenario =
                     ActivityScenario.launch(LearningLabActivity.class)) {
            scenario.onActivity(activity -> {
                LinearLayout previous = null;
                for (int i = 0; i < ids.length; i++) {
                    MaterialButton left = activity.findViewById(ids[i][0]);
                    MaterialButton right = activity.findViewById(ids[i][1]);
                    LinearLayout row = (LinearLayout) left.getParent();
                    assertNotSame(previous, row);
                    assertSame(row, right.getParent());
                    assertEquals(LinearLayout.HORIZONTAL, row.getOrientation());
                    assertEquals(2, row.getChildCount());
                    for (int j = 0; j < 2; j++) {
                        MaterialButton card = (MaterialButton) row.getChildAt(j);
                        assertEquals(ids[i][j], card.getId());
                        assertEquals(1f, ((LinearLayout.LayoutParams)
                                card.getLayoutParams()).weight, 0f);
                        assertEquals(Gravity.CENTER, card.getGravity());
                        assertEquals(MaterialButton.ICON_GRAVITY_TEXT_TOP, card.getIconGravity());
                        assertNotNull(card.getIcon());
                        assertEquals(activity.getColor(fills[i][j]),
                                card.getBackgroundTintList().getDefaultColor());
                        assertTrue(card.isEnabled());
                        assertTrue(card.hasOnClickListeners());
                    }
                    previous = row;
                }
            });
        }
    }
}
