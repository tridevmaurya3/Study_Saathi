package com.tridev.studysaathi.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

import com.tridev.studysaathi.R;

/** A bounded rectangle on the fitted source image, expressed in bitmap coordinates on save. */
public final class ChapterDiagramCropView extends View {
    private final Bitmap bitmap;
    private final RectF image = new RectF();
    private final RectF selected = new RectF();
    private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float startX;
    private float startY;
    private boolean dragging;

    public ChapterDiagramCropView(Context context, Bitmap bitmap) {
        super(context);
        this.bitmap = bitmap;
        outline.setStyle(Paint.Style.STROKE);
        outline.setStrokeWidth(3f * getResources().getDisplayMetrics().density);
        outline.setColor(context.getColor(R.color.ss_primary));
        setContentDescription(context.getString(R.string.study_scan_crop_instruction));
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        float scale = Math.min((float) width / bitmap.getWidth(), (float) height / bitmap.getHeight());
        float fittedWidth = bitmap.getWidth() * scale;
        float fittedHeight = bitmap.getHeight() * scale;
        float left = (width - fittedWidth) / 2;
        float top = (height - fittedHeight) / 2;
        image.set(left, top, left + fittedWidth, top + fittedHeight);
        selected.setEmpty();
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.drawBitmap(bitmap, null, image, bitmapPaint);
        if (!selected.isEmpty()) canvas.drawRect(selected, outline);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        float x = Math.max(image.left, Math.min(image.right, event.getX()));
        float y = Math.max(image.top, Math.min(image.bottom, event.getY()));
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (!image.contains(event.getX(), event.getY())) return false;
                startX = x;
                startY = y;
                selected.setEmpty();
                dragging = true;
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
            case MotionEvent.ACTION_UP:
                if (!dragging) return false;
                selected.set(Math.min(x, startX), Math.min(y, startY),
                        Math.max(x, startX), Math.max(y, startY));
                if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                    dragging = false;
                    performClick();
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                selected.setEmpty();
                invalidate();
                return true;
            default:
                return false;
        }
    }

    @Override public boolean performClick() {
        super.performClick();
        return true;
    }

    @Nullable public Bitmap crop() {
        if (selected.isEmpty() || image.isEmpty()) return null;
        float scale = bitmap.getWidth() / image.width();
        int left = Math.max(0, (int) ((selected.left - image.left) * scale));
        int top = Math.max(0, (int) ((selected.top - image.top) * scale));
        int right = Math.min(bitmap.getWidth(), (int) Math.ceil((selected.right - image.left) * scale));
        int bottom = Math.min(bitmap.getHeight(), (int) Math.ceil((selected.bottom - image.top) * scale));
        if (right - left < 12 || bottom - top < 12) return null;
        return Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top);
    }
}
