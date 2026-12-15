package com.tridev.studysaathi.photo;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

final class PhotoCropView extends View {
    private final RectF image = new RectF();
    private final Paint photo = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint guides = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] points = new float[8];
    private final float handleRadius;
    private Bitmap bitmap;
    private boolean perspective;
    private int active = -1;

    PhotoCropView(Context context) {
        super(context);
        handleRadius = 7 * getResources().getDisplayMetrics().density;
        setBackgroundColor(0xff1e2836);
        setContentDescription("Photo crop. Drag a corner to adjust the crop.");
        setFocusable(true);
    }

    void setPhoto(Bitmap bitmap) {
        this.bitmap = bitmap;
        reset();
    }

    void reset() {
        setCrop(0, 0, 1, 1);
    }

    void setPerspective(boolean value) {
        perspective = value;
        if (!value) reset();
    }

    void setCrop(float left, float top, float right, float bottom) {
        float[] corners = {left, top, right, top, right, bottom, left, bottom};
        System.arraycopy(corners, 0, points, 0, points.length);
        invalidate();
    }

    float[] selection() { return points.clone(); }
    void restore(float[] corners, boolean perspective) {
        this.perspective = perspective;
        System.arraycopy(corners, 0, points, 0, points.length);
        invalidate();
    }

    void setFilter(ColorMatrixColorFilter filter) {
        photo.setColorFilter(filter);
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (bitmap == null) return;
        float scale = Math.min((float) getWidth() / bitmap.getWidth(),
                (float) getHeight() / bitmap.getHeight()) * .94f;
        float width = bitmap.getWidth() * scale;
        float height = bitmap.getHeight() * scale;
        image.set((getWidth() - width) / 2, (getHeight() - height) / 2,
                (getWidth() + width) / 2, (getHeight() + height) / 2);
        canvas.drawBitmap(bitmap, null, image, photo);
        Path outline = new Path();
        outline.moveTo(x(0), y(0));
        for (int corner = 1; corner < 4; corner++) outline.lineTo(x(corner), y(corner));
        outline.close();
        Path shade = new Path();
        shade.setFillType(Path.FillType.EVEN_ODD);
        shade.addRect(image, Path.Direction.CW);
        shade.addPath(outline);
        guides.setStyle(Paint.Style.FILL);
        guides.setColor(0x99000000);
        canvas.drawPath(shade, guides);
        guides.setStyle(Paint.Style.STROKE);
        guides.setStrokeWidth(2);
        guides.setColor(0xff91cbff);
        canvas.drawPath(outline, guides);
        for (int third = 1; third < 3; third++) {
            float t = third / 3f;
            canvas.drawLine(lerp(x(0), x(1), t), lerp(y(0), y(1), t),
                    lerp(x(3), x(2), t), lerp(y(3), y(2), t), guides);
            canvas.drawLine(lerp(x(0), x(3), t), lerp(y(0), y(3), t),
                    lerp(x(1), x(2), t), lerp(y(1), y(2), t), guides);
        }
        for (int corner = 0; corner < 4; corner++) {
            guides.setStyle(Paint.Style.FILL);
            guides.setColor(0xfff5faff);
            canvas.drawCircle(x(corner), y(corner), handleRadius, guides);
            guides.setStyle(Paint.Style.STROKE);
            guides.setColor(0xff2675de);
            canvas.drawCircle(x(corner), y(corner), handleRadius, guides);
        }
    }

    private float x(int corner) { return image.left + points[corner * 2] * image.width(); }
    private float y(int corner) { return image.top + points[corner * 2 + 1] * image.height(); }
    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled() || bitmap == null || image.isEmpty()) return false;
        float x = clamp((event.getX() - image.left) / image.width(), 0, 1);
        float y = clamp((event.getY() - image.top) / image.height(), 0, 1);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                active = -1;
                double closest = handleRadius * 4;
                for (int corner = 0; corner < 4; corner++) {
                    double distance = Math.hypot(x(corner) - event.getX(), y(corner) - event.getY());
                    if (distance < closest) {
                        closest = distance;
                        active = corner;
                    }
                }
                return active >= 0;
            case MotionEvent.ACTION_MOVE:
            case MotionEvent.ACTION_UP:
                if (active < 0) return false;
                moveHandle(x, y);
                if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                    active = -1;
                    performClick();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                active = -1;
                return true;
            default:
                return false;
        }
    }

    @Override public boolean performClick() { return super.performClick(); }

    private void moveHandle(float x, float y) {
        if (perspective) {
            float[] proposed = points.clone();
            proposed[active * 2] = x;
            proposed[active * 2 + 1] = y;
            for (int a = 0; a < 4; a++) {
                int b = (a + 1) % 4;
                int c = (a + 2) % 4;
                float cross = (proposed[2*b] - proposed[2*a]) * (proposed[2*c+1] - proposed[2*b+1])
                        - (proposed[2*b+1] - proposed[2*a+1]) * (proposed[2*c] - proposed[2*b]);
                if (cross < .001f) return;
            }
            System.arraycopy(proposed, 0, points, 0, points.length);
        } else {
            boolean left = active == 0 || active == 3;
            boolean top = active < 2;
            setCrop(left ? Math.min(x, points[2] - .03f) : points[0],
                    top ? Math.min(y, points[5] - .03f) : points[1],
                    left ? points[2] : Math.max(x, points[0] + .03f),
                    top ? points[5] : Math.max(y, points[1] + .03f));
        }
        invalidate();
    }

    Bitmap render(boolean straighten, ColorMatrixColorFilter filter) {
        float[] source = selection();
        for (int i = 0; i < 8; i += 2) {
            source[i] *= bitmap.getWidth();
            source[i + 1] *= bitmap.getHeight();
        }
        int width = Math.max(1, Math.round(Math.max(distance(source, 0, 1), distance(source, 3, 2))));
        int height = Math.max(1, Math.round(Math.max(distance(source, 0, 3), distance(source, 1, 2))));
        Matrix map = new Matrix();
        float[] destination = {0, 0, width, 0, width, height, 0, height};
        if (!map.setPolyToPoly(source, 0, destination, 0, straighten ? 4 : 3)) {
            throw new IllegalArgumentException("Invalid crop");
        }
        Bitmap result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(result);
        canvas.drawColor(0xffffffff);
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        paint.setColorFilter(filter);
        canvas.drawBitmap(bitmap, map, paint);
        return result;
    }

    private static float distance(float[] source, int a, int b) {
        return (float) Math.hypot(source[a*2] - source[b*2], source[a*2+1] - source[b*2+1]);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
