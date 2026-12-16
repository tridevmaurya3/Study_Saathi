package com.tridev.studysaathi.view;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import com.google.mlkit.vision.digitalink.recognition.Ink;
import java.util.ArrayList;
import java.util.List;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

import com.tridev.studysaathi.data.learning.WhiteboardHistory;

public final class StudyWhiteboardView extends View {
    public enum Tool { PEN, ERASER, LINE, RECTANGLE, OVAL, TRIANGLE, ARROW, TEXT }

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
    @Nullable private Runnable startListener;
    @Nullable private java.util.function.BiConsumer<Float,Float> textListener;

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

    public void setOnDrawingStarted(@Nullable Runnable listener) { startListener=listener; }
    public void setOnTextRequested(@Nullable java.util.function.BiConsumer<Float,Float> listener) { textListener=listener; }
    public void addText(String text,float x,float y) {
        if(text.trim().isEmpty())return;
        Path path=new Path(); Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(24*getResources().getDisplayMetrics().scaledDensity);
        p.getTextPath(text,0,text.length(),x,y,path);
        Stroke stroke=new Stroke(path,penColor,1,false);stroke.filled=true;
        stroke.tool=Tool.TEXT;stroke.text=text;stroke.points.add(new float[]{x,y});history.add(stroke);changed();
    }
    public void resetAfterConversion() {
        history.reset(); active=null; revision++; rebuildInk(); invalidate();
    }
    public Ink createDigitalInk() {
        Ink.Builder builder=Ink.builder();
        for(Stroke stroke:history.strokes()){
            // Raster OCR only after an eraser/shape: deleted or geometric strokes must not be read as text.
            if(stroke.tool!=Tool.PEN || stroke.points.isEmpty())return null;
            Ink.Stroke.Builder b=Ink.Stroke.builder();
            for(int j=0;j<stroke.points.size();j++){
                float[] p=stroke.points.get(j); b.addPoint(Ink.Point.create(p[0],p[1],stroke.times.get(j)));
            }
            builder.addStroke(b.build());
        }
        return builder.build();
    }
    public Bitmap createCroppedBitmap() {
        if(ink==null || blank)return createBitmap();
        int left=ink.getWidth(), top=ink.getHeight(), right=-1,bottom=-1;
        int[] row=new int[ink.getWidth()];
        for(int y=0;y<ink.getHeight();y++){
            ink.getPixels(row,0,row.length,0,y,row.length,1);
            for(int x=0;x<row.length;x++)if(Color.alpha(row[x])!=0){
                left=Math.min(left,x);right=Math.max(right,x);top=Math.min(top,y);bottom=Math.max(bottom,y);
            }
        }
        if(right<left)return createBitmap();
        int pad=Math.max(12,(int)(getResources().getDisplayMetrics().density*12));
        left=Math.max(0,left-pad);top=Math.max(0,top-pad);
        right=Math.min(ink.getWidth()-1,right+pad);bottom=Math.min(ink.getHeight()-1,bottom+pad);
        Bitmap out=Bitmap.createBitmap(right-left+1,bottom-top+1,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(out);c.drawColor(Color.WHITE);c.drawBitmap(ink,-left,-top,null);return out;
    }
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
            if (ink != null) ink.recycle();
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
        paint.setStyle(stroke.filled ? Paint.Style.FILL : Paint.Style.STROKE);
        paint.setColor(stroke.color);
        paint.setStrokeWidth(stroke.width);
        paint.setXfermode(stroke.erase ? eraseMode : null);
        canvas.drawPath(stroke.path, paint);
        paint.setXfermode(null);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if(!isEnabled())return false;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if(startListener!=null)startListener.run();
            if(tool==Tool.TEXT){if(textListener!=null)textListener.accept(event.getX(),event.getY());return true;}
            pointerId = event.getPointerId(0);
            startX = event.getX();
            startY = event.getY();
            activeTool = tool;
            boolean erase = tool == Tool.ERASER;
            float width = (erase ? 24 : penWidth) * getResources().getDisplayMetrics().density;
            active = new Stroke(new Path(), penColor, width, erase);
            active.tool=tool;
            addPoint(startX,startY,event.getEventTime());
            invalidate();
            return true;
        }
        if (active == null) return true;
        int pointer = event.findPointerIndex(pointerId);
        if (action == MotionEvent.ACTION_CANCEL || pointer < 0) {
            active = null;
            invalidate();
            if(changeListener!=null)changeListener.run();
        } else if (action == MotionEvent.ACTION_MOVE) {
            for (int i = 0; i < event.getHistorySize(); i++) {
                addPoint(event.getHistoricalX(pointer, i), event.getHistoricalY(pointer, i),event.getHistoricalEventTime(i));
            }
            addPoint(event.getX(pointer), event.getY(pointer),event.getEventTime());
            invalidate();
        } else if (action == MotionEvent.ACTION_UP
                || (action == MotionEvent.ACTION_POINTER_UP && event.getActionIndex() == pointer)) {
            addPoint(event.getX(pointer), event.getY(pointer),event.getEventTime());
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

    private void addPoint(float x,float y,long time){
        active.points.add(new float[]{x,y});active.times.add(time);updatePath(x,y);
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
            case ARROW:
                path.reset();path.moveTo(startX,startY);path.lineTo(x,y);
                double angle=Math.atan2(y-startY,x-startX);
                float size=14*getResources().getDisplayMetrics().density;
                path.moveTo(x-(float)(size*Math.cos(angle-.5)),y-(float)(size*Math.sin(angle-.5)));
                path.lineTo(x,y);
                path.lineTo(x-(float)(size*Math.cos(angle+.5)),y-(float)(size*Math.sin(angle+.5)));
                break;
            default:
                path.reset();
                float left = Math.min(startX, x), top = Math.min(startY, y);
                float right = Math.max(startX, x), bottom = Math.max(startY, y);
                if (activeTool == Tool.OVAL) path.addOval(left, top, right, bottom, Path.Direction.CW);
                else if(activeTool==Tool.TRIANGLE){path.moveTo((left+right)/2,top);path.lineTo(right,bottom);path.lineTo(left,bottom);path.close();}
                else path.addRect(left, top, right, bottom, Path.Direction.CW);
        }
    }

    public String serializeDraft() {
        org.json.JSONArray arr=new org.json.JSONArray();
        try {
            for(Stroke stroke:history.strokes()){
                org.json.JSONObject obj=new org.json.JSONObject();
                obj.put("tool",stroke.tool.name()).put("text",stroke.text).put("color",stroke.color)
                   .put("width",stroke.width/getResources().getDisplayMetrics().density);
                org.json.JSONArray points=new org.json.JSONArray();
                for(int i=0;i<stroke.points.size();i++){
                    float[] p=stroke.points.get(i);
                    points.put(new org.json.JSONArray().put(p[0]/Math.max(1,getWidth())).put(p[1]/Math.max(1,getHeight()))
                            .put(i<stroke.times.size()?stroke.times.get(i):0));
                }
                obj.put("points",points); arr.put(obj);
            }
        }catch(org.json.JSONException ignored){}
        return arr.toString();
    }
    public void restoreDraft(String data) {
        if(getWidth()==0||getHeight()==0){addOnLayoutChangeListener(new OnLayoutChangeListener(){
            @Override public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob){
                if(r>l&&b>t){removeOnLayoutChangeListener(this);restoreDraft(data);if(changeListener!=null)changeListener.run();}
            }
        });return;}
        resetAfterConversion();
        try{
            org.json.JSONArray arr=new org.json.JSONArray(data);
            for(int i=0;i<arr.length();i++){
                org.json.JSONObject obj=arr.getJSONObject(i);
                Tool t=Tool.valueOf(obj.getString("tool"));org.json.JSONArray points=obj.getJSONArray("points");
                if(points.length()==0)continue;
                org.json.JSONArray first=points.getJSONArray(0);
                startX=(float)first.getDouble(0)*getWidth(); startY=(float)first.getDouble(1)*getHeight();
                activeTool=t; active=new Stroke(new Path(),obj.getInt("color"),(float)obj.getDouble("width")*getResources().getDisplayMetrics().density,t==Tool.ERASER);
                active.tool=t;active.text=obj.optString("text");
                if(t==Tool.TEXT){
                    Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setTextSize(24*getResources().getDisplayMetrics().scaledDensity);
                    p.getTextPath(active.text,0,active.text.length(),startX,startY,active.path);active.filled=true;
                    active.points.add(new float[]{startX,startY});
                }else for(int j=0;j<points.length();j++){
                    org.json.JSONArray point=points.getJSONArray(j);
                    addPoint((float)point.getDouble(0)*getWidth(),(float)point.getDouble(1)*getHeight(),point.getLong(2));
                }
                history.add(active);active=null;
            }
        }catch(org.json.JSONException|IllegalArgumentException ignored){active=null;}
        revision++;rebuildInk();invalidate();
    }

    @Override public boolean performClick() { super.performClick(); return true; }

    private static final class Stroke {
        final Path path;
        final int color;
        final float width;
        final boolean erase;
        Tool tool=Tool.PEN; boolean filled; String text="";
        final List<float[]> points=new ArrayList<>();final List<Long> times=new ArrayList<>();

        Stroke(Path path, int color, float width, boolean erase) {
            this.path = path;
            this.color = color;
            this.width = width;
            this.erase = erase;
        }
    }
}
