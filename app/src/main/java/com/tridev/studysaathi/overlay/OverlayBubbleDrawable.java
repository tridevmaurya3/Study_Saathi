package com.tridev.studysaathi.overlay;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** A single outlined shape with a tail at the upper outside corner. */
public final class OverlayBubbleDrawable extends Drawable {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final boolean outgoing;
    private final int fill, stroke;
    private final float unit;
    private int alpha = 255;

    public OverlayBubbleDrawable(boolean outgoing, int fill, int stroke, float density) {
        this.outgoing = outgoing;
        this.fill = fill;
        this.stroke = stroke;
        unit = density;
    }

    @Override protected void onBoundsChange(Rect bounds) {
        float left = .5f * unit, top = .5f * unit;
        float width = bounds.width(), height = bounds.height();
        float right = width - 7.5f * unit, bottom = height - .5f * unit;
        path.reset();
        path.moveTo(left + 13 * unit, top);
        path.lineTo(right - 6 * unit, top);
        path.quadTo(right, top, right, top + 7 * unit);
        path.lineTo(right, top + 8 * unit);
        path.lineTo(width - unit, top + 14 * unit);
        path.lineTo(right, top + 19 * unit);
        path.lineTo(right, bottom - 13 * unit);
        path.quadTo(right, bottom, right - 13 * unit, bottom);
        path.lineTo(left + 13 * unit, bottom);
        path.quadTo(left, bottom, left, bottom - 13 * unit);
        path.lineTo(left, top + 13 * unit);
        path.quadTo(left, top, left + 13 * unit, top);
        path.close();
    }

    @Override public void draw(@NonNull Canvas canvas) {
        canvas.save();
        canvas.translate(getBounds().left, getBounds().top);
        if (!outgoing) {
            canvas.translate(getBounds().width(), 0);
            canvas.scale(-1, 1);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(fill);
        paint.setAlpha(alpha);
        canvas.drawPath(path, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(unit);
        paint.setColor(stroke);
        paint.setAlpha(alpha);
        canvas.drawPath(path, paint);
        canvas.restore();
    }

    @Override public void setAlpha(int alpha) {
        this.alpha = alpha;
        invalidateSelf();
    }
    @Override public void setColorFilter(@Nullable ColorFilter filter) {
        paint.setColorFilter(filter);
        invalidateSelf();
    }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
