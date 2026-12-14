package com.tridev.studysaathi.overlay;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.tridev.studysaathi.R;

/** Compact bottom composer shared by the ordinary and inline dictation states. */
final class OverlayComposerView extends LinearLayout {
    private final LinearLayout compose;
    private final LinearLayout dictation;
    private final TextView dictatedText;
    final EditText question;
    final TextView attach;
    final View microphone;
    final View send;
    final View cancel;
    final View stop;
    final View sendDictated;
    final OverlayVoiceWave wave;
    final TextView voiceStatus;

    OverlayComposerView(Context context, EditText input) {
        super(context);
        question = input;
        setOrientation(VERTICAL);

        dictatedText = label("", 13);
        dictatedText.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        dictatedText.setSingleLine(true);
        dictatedText.setEllipsize(TextUtils.TruncateAt.END);
        dictatedText.setPadding(dp(9), 0, dp(9), 0);
        dictatedText.setBackground(rounded(0xffeaf2ff, 0xffdae7fa, 10));
        LayoutParams draft = new LayoutParams(-1, dp(28));
        draft.topMargin = dp(4);
        addView(dictatedText, draft);

        FrameLayout frame = new FrameLayout(context);
        frame.setBackground(rounded(Color.WHITE, 0xffb5caea, 18));
        LayoutParams frameParams = new LayoutParams(-1, dp(46));
        frameParams.topMargin = dp(5);
        addView(frame, frameParams);

        compose = new LinearLayout(context);
        compose.setGravity(Gravity.CENTER_VERTICAL);
        compose.setPadding(dp(4), 0, dp(3), 0);
        frame.addView(compose, new FrameLayout.LayoutParams(-1, -1));
        attach = control("＋", R.string.overlay_attach);
        attach.setBackground(rounded(0xffedf4ff, 0xffdae7f8, 11));
        compose.addView(attach, new LayoutParams(dp(37), dp(36)));

        question.setHint(R.string.overlay_question_hint);
        question.setTextColor(0xff192840);
        question.setHintTextColor(0xff61758e);
        question.setTextSize(14);
        question.setSingleLine(true);
        question.setImeOptions(EditorInfo.IME_ACTION_SEND);
        question.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        question.setPadding(dp(8), 0, dp(4), 0);
        question.setBackground(null);
        question.setShowSoftInputOnFocus(true);
        compose.addView(question, new LayoutParams(0, -1, 1));
        microphone = icon(R.drawable.ic_overlay_mic_outline, R.string.overlay_dictate);
        send = icon(R.drawable.ic_overlay_send_wide, R.string.overlay_send);
        compose.addView(microphone, new LayoutParams(dp(42), -1));
        compose.addView(send, new LayoutParams(dp(42), -1));

        dictation = new LinearLayout(context);
        dictation.setGravity(Gravity.CENTER_VERTICAL);
        frame.addView(dictation, new FrameLayout.LayoutParams(-1, -1));
        cancel = control("×", R.string.overlay_cancel_dictation);
        dictation.addView(cancel, new LayoutParams(dp(44), -1));

        LinearLayout voiceCenter = new LinearLayout(context);
        voiceCenter.setGravity(Gravity.CENTER);
        dictation.addView(voiceCenter, new LayoutParams(0, -1, 1));
        wave = new OverlayVoiceWave(context);
        voiceCenter.addView(wave, new LayoutParams(dp(70), dp(19)));
        voiceStatus = label(context.getString(R.string.overlay_begin_speaking), 10);
        voiceStatus.setSingleLine(true);
        voiceCenter.addView(voiceStatus, new LayoutParams(-2, -2));

        stop = control("▪", R.string.overlay_stop_dictation);
        dictation.addView(stop, new LayoutParams(dp(39), -1));
        sendDictated = icon(R.drawable.ic_overlay_send_wide, R.string.overlay_send_dictated);
        dictation.addView(sendDictated, new LayoutParams(dp(42), -1));
        render(false, false, false);
    }

    void render(boolean dictating, boolean hasMessage, boolean asking) {
        compose.setVisibility(dictating ? GONE : VISIBLE);
        dictation.setVisibility(dictating ? VISIBLE : GONE);
        send.setVisibility(hasMessage ? VISIBLE : GONE);
        microphone.setVisibility(hasMessage ? GONE : VISIBLE);
        send.setEnabled(!asking && hasMessage);
        microphone.setEnabled(!asking);
        dictatedText.setText(question.getText().toString());
        dictatedText.setVisibility(dictating && question.length() > 0 ? VISIBLE : GONE);
        sendDictated.setEnabled(hasMessage && !asking);
        sendDictated.setAlpha(sendDictated.isEnabled() ? 1f : .35f);
        if (!dictating) wave.setVisibility(INVISIBLE);
    }

    private TextView control(String title, int description) {
        TextView view = label(title, 22);
        view.setGravity(Gravity.CENTER);
        view.setContentDescription(getContext().getString(description));
        return view;
    }

    private TextView label(String title, int size) {
        TextView view = new TextView(getContext());
        view.setText(title);
        view.setTextSize(size);
        view.setTextColor(0xff2a3e5b);
        return view;
    }

    private ImageButton icon(int drawable, int description) {
        ImageButton view = new ImageButton(getContext());
        view.setBackground(null);
        view.setImageResource(drawable);
        view.setScaleType(ImageView.ScaleType.CENTER);
        view.setContentDescription(getContext().getString(description));
        return view;
    }

    private GradientDrawable rounded(int fill, int stroke, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(fill);
        background.setCornerRadius(dp(radius));
        background.setStroke(dp(1), stroke);
        return background;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
