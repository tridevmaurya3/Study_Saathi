package com.tridev.studysaathi.ui.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Draws a caption-derived clock; it does not assert image recognition. */
final class ClockFaceView extends View {
    private final int hour, minute;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    ClockFaceView(Context context, int hour, int minute) {
        super(context); this.hour = hour; this.minute = minute;
        setContentDescription(String.format(java.util.Locale.ROOT, "Illustrative clock for caption: %d:%02d",hour,minute));
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float r = Math.min(getWidth(), getHeight()) * .46f;
        float x = getWidth()/2f, y = getHeight()/2f;
        paint.setStyle(Paint.Style.FILL); paint.setColor(0xffd8b483); canvas.drawCircle(x,y,r,paint);
        paint.setColor(0xfffff8e8); canvas.drawCircle(x,y,r*.9f,paint);
        paint.setColor(0xff493b30); paint.setTextSize(r*.19f); paint.setTextAlign(Paint.Align.CENTER);
        for (int i=1; i<=12; i++) {
            double a = i * Math.PI / 6;
            canvas.drawText(String.valueOf(i), x+(float)Math.sin(a)*r*.72f,
                    y-(float)Math.cos(a)*r*.72f+r*.07f, paint);
        }
        paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeWidth(r*.055f);
        double a = (hour + minute / 60d) * Math.PI / 6;
        canvas.drawLine(x,y,x+(float)Math.sin(a)*r*.46f,y-(float)Math.cos(a)*r*.46f,paint);
        paint.setStrokeWidth(r*.04f);
        double m = minute * Math.PI / 30;
        canvas.drawLine(x,y,x+(float)Math.sin(m)*r*.59f,y-(float)Math.cos(m)*r*.59f,paint);
        canvas.drawCircle(x,y,r*.065f,paint);
    }
}
