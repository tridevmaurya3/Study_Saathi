package com.tridev.studysaathi.overlay;

import android.content.Context;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

final class OverlayVoiceNoteView extends LinearLayout {
    final TextView detail, remove, stop, play, send;

    OverlayVoiceNoteView(Context context) {
        super(context);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(3), dp(3), dp(3), dp(3));
        detail = label(context, "", 12);
        detail.setGravity(Gravity.CENTER_VERTICAL);
        detail.setPadding(dp(6), 0, 0, 0);
        remove = action(context, "×", "वॉइस नोट हटाएँ");
        stop = action(context, "■", "रिकॉर्डिंग रोकें");
        play = action(context, "▶", "वॉइस नोट सुनें");
        send = action(context, "➤", "वॉइस नोट भेजें");
        addView(remove, new LayoutParams(dp(40), dp(42)));
        addView(detail, new LayoutParams(0, dp(42), 1));
        addView(stop, new LayoutParams(dp(42), dp(42)));
        addView(play, new LayoutParams(dp(42), dp(42)));
        addView(send, new LayoutParams(dp(42), dp(42)));
    }

    void render(boolean ready, boolean recording, boolean playing, long duration) {
        detail.setText((ready ? "वॉइस नोट" : recording ? "रिकॉर्डिंग" : "माइक खुल रहा है…")
                + (ready || recording ? "  ·  " + OverlayVoiceNoteFile.duration(duration) : ""));
        stop.setVisibility(recording ? VISIBLE : GONE);
        play.setVisibility(ready ? VISIBLE : GONE);
        send.setVisibility(ready ? VISIBLE : GONE);
        play.setText(playing ? "■" : "▶");
        play.setContentDescription(playing ? "वॉइस नोट सुनना रोकें" : "वॉइस नोट सुनें");
    }

    private TextView action(Context context, String value, String description) {
        TextView view = label(context, value, 20);
        view.setGravity(Gravity.CENTER);
        view.setContentDescription(description);
        return view;
    }

    private TextView label(Context context, String value, int size) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(0xff2457c5);
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
