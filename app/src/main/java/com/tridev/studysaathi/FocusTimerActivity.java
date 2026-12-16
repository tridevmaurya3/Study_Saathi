package com.tridev.studysaathi;

import android.Manifest;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.widget.ListPopupWindow;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.progressindicator.CircularProgressIndicator;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

public final class FocusTimerActivity extends CompactStudyToolActivity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::refresh;
    private SharedPreferences prefs;
    private boolean study;
    private long deadline, remaining, total;
    private TextView clock, status;
    private CircularProgressIndicator ring;
    private MaterialButton studyTab, breakTab, start, reset;
    private final MaterialButton[] presets = new MaterialButton[3];
    private static final int[] PRESET_MINUTES = {15, 25, 45};

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences(FocusTimerReminderReceiver.PREFS, MODE_PRIVATE);
        study = prefs.getBoolean("study", true);
        deadline = prefs.getLong("deadline", 0);
        total = prefs.getLong("total", defaultDuration());
        remaining = prefs.getLong("remaining", total);
        openPage("Focus Timer");
        LinearLayout tabs = row();
        studyTab = button("Study", true);
        breakTab = softButton("Break", R.color.ss_teal_soft, R.color.ss_teal_border, R.color.ss_secondary);
        studyTab.setOnClickListener(v -> selectMode(true));
        breakTab.setOnClickListener(v -> selectMode(false));
        split(tabs, studyTab, breakTab);
        add(content, tabs);

        FrameLayout dial = new FrameLayout(this);
        LinearLayout.LayoutParams dialParams = new LinearLayout.LayoutParams(-1, dp(206));
        dialParams.setMargins(0, dp(5), 0, dp(8));
        content.addView(dial, dialParams);
        ring = new CircularProgressIndicator(this);
        ring.setIndicatorSize(dp(170));
        ring.setTrackThickness(dp(8));
        ring.setIndicatorColor(getColor(R.color.ss_primary));
        ring.setTrackColor(getColor(R.color.ss_blue_border));
        ring.setMax(1000);
        dial.addView(ring, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        LinearLayout readout = column();
        readout.setGravity(Gravity.CENTER);
        clock = label("", 38, true);
        status = label("", 14, false);
        readout.addView(clock);
        readout.addView(status);
        dial.addView(readout, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        LinearLayout shortcuts = row();
        for (int i = 0; i < PRESET_MINUTES.length; i++) {
            int minutes = PRESET_MINUTES[i];
            presets[i] = button(minutes + " min", false);
            presets[i].setOnClickListener(v -> setDuration(minutes));
        }
        split(shortcuts, presets);
        add(content, shortcuts);

        start = softButton("Start", R.color.ss_green_soft, R.color.ss_green_border, R.color.ss_success);
        start.setOnClickListener(v -> toggleTimer());
        reset = softButton("Reset", R.color.ss_red_soft, R.color.ss_red_border, R.color.ss_error);
        reset.setOnClickListener(v -> setDuration((int) (total / 60_000)));
        MaterialButton settings = softButton("Settings", R.color.ss_purple_soft, R.color.ss_purple_border, R.color.ss_purple_ink);
        settings.setOnClickListener(v -> showSettings());
        LinearLayout timerActions = row();
        split(timerActions, start, reset, settings);
        add(content, timerActions);
    }

    @Override protected void onStart() {
        super.onStart();
        refresh();
    }

    @Override protected void onStop() {
        handler.removeCallbacks(tick);
        super.onStop();
    }

    private long defaultDuration() {
        return prefs.getInt(study ? "study_minutes" : "break_minutes", study ? 25 : 5) * 60_000L;
    }

    private void selectMode(boolean newStudy) {
        if (study == newStudy) return;
        study = newStudy;
        setDuration((int) (defaultDuration() / 60_000));
    }

    private void setDuration(int minutes) {
        FocusTimerReminderReceiver.cancel(this);
        deadline = 0;
        total = minutes * 60_000L;
        remaining = total;
        persist();
        refresh();
    }

    private void toggleTimer() {
        long now = SystemClock.elapsedRealtime();
        if (deadline > 0) {
            remaining = Math.max(0, deadline - now);
            FocusTimerReminderReceiver.cancel(this);
            deadline = 0;
            persist();
        } else {
            if (remaining == 0) remaining = total;
            deadline = now + remaining;
            persist();
            FocusTimerReminderReceiver.schedule(this, deadline, study);
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED
                    && !prefs.getBoolean("asked_notifications", false)) {
                prefs.edit().putBoolean("asked_notifications", true).apply();
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 100);
            }
        }
        refresh();
    }

    private void persist() {
        prefs.edit().putBoolean("study", study).putLong("deadline", deadline)
                .putLong("total", total).putLong("remaining", remaining).apply();
    }

    private void refresh() {
        handler.removeCallbacks(tick);
        boolean running = deadline > 0;
        if (running) {
            long now = SystemClock.elapsedRealtime();
            remaining = Math.min(total, Math.max(0, deadline - now));
            if (remaining == 0) {
                FocusTimerReminderReceiver.notifyIfPending(this, deadline, study);
                deadline = 0;
                persist();
                running = false;
            } else if (deadline - now > total) {
                // The elapsed realtime clock restarted after a device reboot.
                deadline = 0;
                remaining = total;
                FocusTimerReminderReceiver.cancel(this);
                persist();
                running = false;
            }
        }
        long seconds = (remaining + 999) / 1000;
        clock.setText(String.format(Locale.getDefault(), "%02d:%02d", seconds / 60, seconds % 60));
        ring.setProgressCompat((int) (remaining * 1000 / total), false);
        status.setText(remaining == 0 ? (study ? "Time for a break" : "Break complete")
                : running ? (study ? "Stay focused" : "Take a break")
                : remaining < total ? "Paused" : study ? "Ready to focus" : "Ready for a break");
        start.setText(running ? "Pause" : remaining > 0 && remaining < total ? "Resume" : "Start");
        paintButton(studyTab, study);
        if (study) {
            paintSoftButton(breakTab, R.color.ss_teal_soft, R.color.ss_teal_border, R.color.ss_secondary, false);
        } else {
            paintSoftButton(breakTab, R.color.ss_secondary, R.color.ss_secondary, R.color.ss_on_secondary, false);
        }
        breakTab.setSelected(!study);
        studyTab.setSelected(study);
        studyTab.setEnabled(!running);
        breakTab.setEnabled(!running);
        for (int i = 0; i < presets.length; i++) {
            presets[i].setEnabled(study && !running);
            paintButton(presets[i], study && total == PRESET_MINUTES[i] * 60_000L);
        }
        if (running) handler.postDelayed(tick, Math.min(remaining, 250));
    }

    private void showSettings() {
        LinearLayout body = column();
        add(body, label("Timer Settings", 20, true));
        int[] durations = {prefs.getInt("study_minutes", 25), prefs.getInt("break_minutes", 5)};
        add(body, durationPicker("Study duration", durations[0], 5, 90, minutes -> durations[0] = minutes));
        add(body, durationPicker("Break duration", durations[1], 1, 30, minutes -> durations[1] = minutes));
        MaterialSwitch sound = new MaterialSwitch(this);
        sound.setText("Sound");
        sound.setChecked(prefs.getBoolean("sound", true));
        sound.setMinHeight(dp(48));
        sound.setThumbTintList(ColorStateList.valueOf(getColor(R.color.ss_primary)));
        add(body, sound);
        MaterialButton cancel = button("Cancel", false);
        MaterialButton save = button("Save", true);
        LinearLayout actions = row();
        split(actions, cancel, save);
        add(body, actions);
        BottomSheetDialog dialog = sheet(body);
        cancel.setOnClickListener(v -> dialog.dismiss());
        save.setOnClickListener(v -> {
            long previousDefault = defaultDuration();
            prefs.edit().putInt("study_minutes", durations[0]).putInt("break_minutes", durations[1])
                    .putBoolean("sound", sound.isChecked()).apply();
            if (deadline == 0 && remaining == total && previousDefault != defaultDuration()) {
                setDuration((int) (defaultDuration() / 60_000L));
            }
            dialog.dismiss();
        });
        dialog.show();
    }

    private MaterialButton durationPicker(String title, int current, int min, int max, IntConsumer onChoice) {
        MaterialButton picker = button(title + ": " + current + " min ⌄", false);
        picker.setOnClickListener(v -> {
            List<String> options = new ArrayList<>();
            for (int duration = min; duration <= max; duration++) options.add(duration + " min");
            ListPopupWindow popup = new ListPopupWindow(this);
            popup.setAnchorView(picker);
            popup.setWidth(picker.getWidth());
            popup.setModal(true);
            popup.setBackgroundDrawable(getDrawable(R.drawable.bg_professional_dropdown_popup));
            popup.setAdapter(new ArrayAdapter<>(this, R.layout.item_professional_dropdown, options));
            popup.setOnItemClickListener((parent, view, position, id) -> {
                picker.setText(title + ": " + options.get(position) + " ⌄");
                onChoice.accept(min + position);
                popup.dismiss();
            });
            popup.show();
        });
        return picker;
    }
}

