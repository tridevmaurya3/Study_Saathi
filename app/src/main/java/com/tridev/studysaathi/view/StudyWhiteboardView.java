package com.tridev.studysaathi.view;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

import com.tridev.studysaathi.data.learning.WhiteboardHistory;

public final class StudyWhiteboardView extends View {
    public enum Tool { PEN, ERASER, LINE, RECTANGLE, OVAL }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint();
    private final PorterDuffXfermode eraseMode = new PorterDuffXfermode(PorterDuff.Mode.CLEAR);
    private final WhiteboardHistory<Stroke> history = new WhiteboardHistory<>();
    private Tool tool = Tool.PEN;
    private int penColor = Color.rgb(31, 54, 96);
    private float penWidth = 4f;
    private boolean grid;
    private Stroke active;
    private Tool activeTool;
    private float startX;
    private float startY;
    private int pointerId;
    private int revision;
    private boolean blank = true;
    private Bitmap ink;
    @Nullable private Runnable changeListener;

    public StudyWhiteboardView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        gridPaint.setColor(Color.rgb(223, 231, 246));
        setBackgroundColor(Color.WHITE);
    }

    public void setTool(Tool tool) { this.tool = tool; }
    public Tool getTool() { return tool; }
    public void setPenColor(int color) { penColor = color; }
    public void setPenWidth(float dp) { penWidth = dp; }
    public boolean usesGrid() { return grid; }
    public void setGrid(boolean enabled) { grid = enabled; invalidate(); }
    public int getRevision() { return revision; }
    public boolean isDrawing() { return active != null; }
    public boolean canUndo() { return history.canUndo(); }
    public boolean canRedo() { return history.canRedo(); }

    public void setOnBoardChanged(@Nullable Runnable listener) { changeListener = listener; }

    public void undo() {
        if (!history.canUndo()) return;
        history.undo();
        changed();
    }

    public void redo() {
        if (!history.canRedo()) return;
        history.redo();
        changed();
    }

    public void clearBoard() {
        if (history.strokes().isEmpty()) return;
        history.clear();
        changed();
    }

    private void changed() {
        active = null;
        revision++;
        rebuildInk();
        invalidate();
        if (changeListener != null) changeListener.run();
    }

    public boolean isBlank() { return blank; }

    private void rebuildInk() {
        if (getWidth() == 0 || getHeight() == 0) return;
        if (ink == null || ink.getWidth() != getWidth() || ink.getHeight() != getHeight()) {
            ink = Bitmap.createBitmap(getWidth(), getHeight(), Bitmap.Config.ARGB_8888);
        } else {
            ink.eraseColor(Color.TRANSPARENT);
        }
        Canvas canvas = new Canvas(ink);
        for (Stroke stroke : history.strokes()) drawStroke(canvas, stroke);
        blank = !containsInk();
    }

    private boolean containsInk() {
        int[] row = new int[ink.getWidth()];
        for (int y = 0; y < ink.getHeight(); y++) {
            ink.getPixels(row, 0, row.length, 0, y, row.length, 1);
            for (int pixel : row) if (Color.alpha(pixel) != 0) return true;
        }
        return false;
    }

    public Bitmap createBitmap() {
        return createBitmap(false);
    }

    public Bitmap createBitmap(boolean includeGrid) {
        Bitmap bitmap = Bitmap.createBitmap(Math.max(1, getWidth()), Math.max(1, getHeight()),
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(Color.WHITE);
        if (includeGrid && grid) drawGrid(canvas);
        if (ink != null) canvas.drawBitmap(ink, 0, 0, null);
        return bitmap;
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        rebuildInk();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (grid) drawGrid(canvas);
        if (active != null && active.erase) {
            int layer = canvas.saveLayer(0, 0, getWidth(), getHeight(), null);
            if (ink != null) canvas.drawBitmap(ink, 0, 0, null);
            drawStroke(canvas, active);
            canvas.restoreToCount(layer);
        } else {
            if (ink != null) canvas.drawBitmap(ink, 0, 0, null);
            if (active != null) drawStroke(canvas, active);
        }
    }

    private void drawGrid(Canvas canvas) {
        float step = 24 * getResources().getDisplayMetrics().density;
        for (float x = step; x < getWidth(); x += step) canvas.drawLine(x, 0, x, getHeight(), gridPaint);
        for (float y = step; y < getHeight(); y += step) canvas.drawLine(0, y, getWidth(), y, gridPaint);
    }

    private void drawStroke(Canvas canvas, Stroke stroke) {
        paint.setColor(stroke.color);
        paint.setStrokeWidth(stroke.width);
        paint.setXfermode(stroke.erase ? eraseMode : null);
        canvas.drawPath(stroke.path, paint);
        paint.setXfermode(null);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            pointerId = event.getPointerId(0);
            startX = event.getX();
            startY = event.getY();
            activeTool = tool;
            boolean erase = tool == Tool.ERASER;
            float width = (erase ? 24 : penWidth) * getResources().getDisplayMetrics().density;
            active = new Stroke(new Path(), penColor, width, erase);
            updatePath(startX, startY);
            invalidate();
            return true;
        }
        if (active == null) return true;
        int pointer = event.findPointerIndex(pointerId);
        if (action == MotionEvent.ACTION_CANCEL || pointer < 0) {
            active = null;
            invalidate();
        } else if (action == MotionEvent.ACTION_MOVE) {
            for (int i = 0; i < event.getHistorySize(); i++) {
                updatePath(event.getHistoricalX(pointer, i), event.getHistoricalY(pointer, i));
            }
            updatePath(event.getX(pointer), event.getY(pointer));
            invalidate();
        } else if (action == MotionEvent.ACTION_UP
                || (action == MotionEvent.ACTION_POINTER_UP && event.getActionIndex() == pointer)) {
            updatePath(event.getX(pointer), event.getY(pointer));
            Stroke completed = active;
            active = null;
            history.add(completed);
            revision++;
            if (ink == null) {
                rebuildInk();
            } else {
                drawStroke(new Canvas(ink), completed);
                if (completed.erase || blank) blank = !containsInk();
            }
            invalidate();
            if (changeListener != null) changeListener.run();
            performClick();
        }
        return true;
    }

    private void updatePath(float x, float y) {
        Path path = active.path;
        switch (activeTool) {
            case PEN:
            case ERASER:
                if (path.isEmpty()) {
                    path.moveTo(startX, startY);
                    path.lineTo(startX + .01f, startY);
                }
                path.lineTo(x, y);
                break;
            case LINE:
                path.reset();
                path.moveTo(startX, startY);
                path.lineTo(x, y);
                break;
            default:
                path.reset();
                float left = Math.min(startX, x), top = Math.min(startY, y);
                float right = Math.max(startX, x), bottom = Math.max(startY, y);
                if (activeTool == Tool.OVAL) path.addOval(left, top, right, bottom, Path.Direction.CW);
                else path.addRect(left, top, right, bottom, Path.Direction.CW);
        }
    }

    @Override public boolean performClick() { super.performClick(); return true; }

    private static final class Stroke {
        final Path path;
        final int color;
        final float width;
        final boolean erase;

        Stroke(Path path, int color, float width, boolean erase) {
            this.path = path;
            this.color = color;
            this.width = width;
            this.erase = erase;
        }
    }
}
