package com.tridev.studysaathi.overlay;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

import androidx.annotation.NonNull;

/** Small waveform that only draws while the recognizer reports active speech. */
public final class OverlayVoiceWave extends View {
    private static final int BARS = 17;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float level;

    OverlayVoiceWave(Context context) {
        super(context);
        paint.setColor(Color.rgb(104, 151, 231));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(2 * getResources().getDisplayMetrics().density);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void setLevel(float rms) {
        level = Math.max(.12f, Math.min(1f, rms / 10f));
        invalidate();
    }

    @Override protected void onDraw(@NonNull Canvas canvas) {
        float spacing = Math.min(getWidth() / (BARS + 2f), 5 * getResources().getDisplayMetrics().density);
        float start = (getWidth() - (BARS - 1) * spacing) / 2;
        float phase = SystemClock.uptimeMillis() / 100f;
        float center = getHeight() / 2f;
        for (int index = 0; index < BARS; index++) {
            float envelope = 1 - Math.abs(index - 8) / 11f;
            float oscillation = .35f + .65f * Math.abs((float) Math.sin(phase + index * .7f));
            float span = Math.max(1, center * .90f * envelope * oscillation * level);
            float x = start + index * spacing;
            canvas.drawLine(x, center - span, x, center + span, paint);
        }
        if (isShown()) postInvalidateOnAnimation();
    }
}
