package com.tridev.studysaathi.ui.widget;

import android.content.Context;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.graphics.drawable.GradientDrawable;
import androidx.core.content.ContextCompat;
import com.tridev.studysaathi.R;
import com.tridev.studysaathi.data.content.structured.StructuredOcr;

/** Shared read-only native renderer for approved and draft OCR. */
public final class StructuredOcrView extends LinearLayout {
    private String raw = "";
    private float textSize = 17f;
    private boolean rawMode;
    private static final java.util.concurrent.ExecutorService VISUAL_WORKER =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private int visualGeneration;
    private boolean visualPending, visualMissing;
    private java.util.List<android.graphics.Bitmap> sourceStrips = java.util.Collections.emptyList();
    private int detectedFigures;

    public StructuredOcrView(Context context) { this(context, null); }
    public StructuredOcrView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
    }
    public void setText(CharSequence text) {
        raw = text == null ? "" : text.toString();
        rawMode = false;
        visualGeneration++;
        visualPending = false; visualMissing = false; detectedFigures = 0;
        sourceStrips = java.util.Collections.emptyList();
        render();
    }
    /** Original visual regions, not synthetic figures. The entire source remains in order;
     * ambiguous OCR numbers never replace source pixels. Runs outside the UI thread. */
    public void setSourcePage(String path) {
        final int generation = ++visualGeneration;
        sourceStrips = java.util.Collections.emptyList();
        visualMissing = false; visualPending = false; detectedFigures = 0;
        if (!com.tridev.studysaathi.data.content.structured.SourceCircleRegions.needsSourceVisual(raw)) { render(); return; }
        final boolean clockPage=com.tridev.studysaathi.data.content.structured.SourceCircleRegions.hasClockEvidence(raw);
        visualPending = true; render();
        final Context app = getContext().getApplicationContext();
        VISUAL_WORKER.execute(() -> {
            java.util.List<android.graphics.Bitmap> strips = new java.util.ArrayList<>();
            int count = 0;
            try {
                java.io.File source = com.tridev.studysaathi.data.content.storage.DigitalChapterFiles.localScan(app, path);
                android.graphics.BitmapFactory.Options opts = new android.graphics.BitmapFactory.Options();
                opts.inJustDecodeBounds = true;
                android.graphics.BitmapFactory.decodeFile(source.getAbsolutePath(), opts);
                opts.inSampleSize = 1;
                while (Math.max(opts.outWidth, opts.outHeight) / opts.inSampleSize > 2200) opts.inSampleSize *= 2;
                opts.inJustDecodeBounds = false;
                android.graphics.Bitmap page = android.graphics.BitmapFactory.decodeFile(source.getAbsolutePath(), opts);
                if (page != null) {
                    int w=600,h=Math.round(page.getHeight()*600f/page.getWidth());
                    java.util.List<com.tridev.studysaathi.data.content.structured.SourceCircleRegions.Circle> circles =
                            java.util.Collections.emptyList();
                    if(clockPage&&h>=200&&h<=1600){
                        android.graphics.Bitmap scaled=android.graphics.Bitmap.createScaledBitmap(page,w,h,true);
                        int[] pixels=new int[w*h]; scaled.getPixels(pixels,0,w,0,0,w,h);
                        circles=com.tridev.studysaathi.data.content.structured.SourceCircleRegions.detect(pixels,w,h);
                        if(scaled!=page)scaled.recycle();
                    }
                    count=circles.size();
                    // Cut only between visual rows. Retain every source pixel, including captions,
                    // paragraphs, exercises and handwritten answers, in vertical source order.
                    java.util.List<Integer> cuts=new java.util.ArrayList<>();
                    cuts.add(0);
                    if(!circles.isEmpty()){
                        int rowBottom=0;
                        for(int i=0;i<circles.size();){
                            int j=i+1,top=circles.get(i).y-circles.get(i).r;
                            int bottom=circles.get(i).y+circles.get(i).r;
                            while(j<circles.size()&&Math.abs(circles.get(j).y-circles.get(i).y)<w*.055){
                                top=Math.min(top,circles.get(j).y-circles.get(j).r);
                                bottom=Math.max(bottom,circles.get(j).y+circles.get(j).r);j++;
                            }
                            int cut=i==0?Math.max(0,top-12):Math.max(rowBottom+5,top-8);
                            int actual=Math.min(page.getHeight(),Math.round(cut*page.getHeight()/(float)h));
                            if(actual>cuts.get(cuts.size()-1)+12)cuts.add(actual);
                            rowBottom=bottom;i=j;
                        }
                    }
                    cuts.add(page.getHeight());
                    for(int i=1;i<cuts.size();i++){
                        int start=cuts.get(i-1),height=cuts.get(i)-start;
                        if(height>0)strips.add(android.graphics.Bitmap.createBitmap(page,0,start,page.getWidth(),height));
                    }
                }
            } catch (Exception unavailable) { strips.clear(); }
            final int figures=count;
            post(() -> {
                if(generation!=visualGeneration)return;
                sourceStrips=strips; detectedFigures=figures; visualPending=false; visualMissing=strips.isEmpty();
                render();
            });
        });
    }
    public void setRawMode(boolean showRaw) { rawMode = showRaw; render(); }
    public boolean isRawMode() { return rawMode; }
    public void setText(int resource) { setText(getContext().getText(resource)); }
    public void setTextSize(float value) { setTextSize(TypedValue.COMPLEX_UNIT_SP, value); }
    public void setTextSize(int unit, float value) {
        textSize = TypedValue.applyDimension(unit, value, getResources().getDisplayMetrics())
                / getResources().getDisplayMetrics().scaledDensity;
        render();
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private int color(int res) { return ContextCompat.getColor(getContext(), res); }
    private TextView text(String value, boolean bold) {
        TextView view = new TextView(getContext());
        view.setText(value);
        view.setTextColor(color(R.color.ss_text_primary));
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize);
        view.setTextIsSelectable(true);
        view.setLineSpacing(dp(3), 1.0f);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }
    private GradientDrawable surface(boolean shaded) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color(shaded ? R.color.ss_surface_soft : R.color.ss_surface));
        drawable.setStroke(dp(1), color(R.color.ss_outline));
        drawable.setCornerRadius(dp(5));
        return drawable;
    }
    private void render() {
        removeAllViews();
        if (rawMode) { addView(text(raw, false), new LayoutParams(-1, -2)); return; }
        if (visualPending) {
            addView(text("Checking original illustrations…", false)); return;
        }
        if (!sourceStrips.isEmpty()) {
            TextView note=text(detectedFigures>0 ? "Original illustrations · source order" : "Original page · visual verification required", true);
            note.setTextSize(13); addView(note,new LayoutParams(-1,-2));
            for(android.graphics.Bitmap strip:sourceStrips){
                android.widget.ImageView picture=new android.widget.ImageView(getContext());
                picture.setAdjustViewBounds(true); picture.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                picture.setImageBitmap(strip); picture.setContentDescription("Original scan region");
                LayoutParams lp=new LayoutParams(-1,-2);lp.bottomMargin=dp(4);addView(picture,lp);
            }
            return;
        }
        if(visualMissing) {
            TextView warning=text("Original illustration unavailable. OCR text below requires source review.",true);
            warning.setTextSize(13); addView(warning);
        }
        String clean = raw.trim();
        String readable = (clean.startsWith("[") || clean.startsWith("{"))
                && (clean.contains("\"question\"") || clean.contains("\"question_hindi\"") || clean.contains("\"BOOK_PAGE_OCR\""))
                ? com.tridev.studysaathi.data.content.structured.ExercisePresentation.display(clean) : raw;
        StructuredOcr.Document document = StructuredOcr.parse(readable);
        // Retain the existing bilingual contents recognition where it has evidence.
        boolean hasTable = false;
        for (StructuredOcr.Block block : document.blocks) if (block.kind == StructuredOcr.Kind.TABLE || block.kind == StructuredOcr.Kind.CLOCKS) hasTable = true;
        if (!hasTable) {
            for (com.tridev.studysaathi.ui.OcrReadingFormat.Block block : com.tridev.studysaathi.ui.OcrReadingFormat.parse(readable)) {
                if (block.kind == com.tridev.studysaathi.ui.OcrReadingFormat.Kind.CONTENTS) {
                    com.tridev.studysaathi.ui.OcrReadingView.render(this, readable, textSize);
                    return;
                }
            }
        }
        for (StructuredOcr.Block block : document.blocks) {
            LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            params.bottomMargin = dp(8);
            if (block.kind == StructuredOcr.Kind.CLOCKS) {
                LinearLayout clocks = new LinearLayout(getContext());
                clocks.setOrientation(VERTICAL);
                TextView note = text("Unverified OCR captions · See original scan for figures", false);
                note.setTextSize(12); clocks.addView(note, new LayoutParams(-1, -2));
                for (int start = 0; start < block.rows.size(); start += 4) {
                    LinearLayout group = new LinearLayout(getContext());
                    group.setOrientation(HORIZONTAL);
                    for (int offset = 0; offset < 4; offset++) {
                        LinearLayout item = new LinearLayout(getContext());
                        item.setOrientation(VERTICAL); item.setGravity(Gravity.CENTER);
                        LayoutParams cell = new LayoutParams(0, -2, 1);
                        cell.setMargins(dp(2), dp(3), dp(2), dp(3)); group.addView(item, cell);
                        if (start + offset >= block.rows.size()) continue;
                        java.util.List<String> data = block.rows.get(start + offset);
                        item.setBackground(surface(true)); item.setPadding(dp(2), dp(4), dp(2), dp(4));
                        TextView name = text(data.get(0), true); name.setTextSize(12); name.setGravity(Gravity.CENTER);
                        item.addView(name, new LayoutParams(-1, -2));
                        TextView time = text("OCR: " + data.get(1), false); time.setTextSize(12); time.setGravity(Gravity.CENTER);
                        time.setTextColor(color(R.color.ss_primary)); item.addView(time, new LayoutParams(-1, -2));
                    }
                    clocks.addView(group, new LayoutParams(-1, -2));
                }
                addView(clocks, params);
            } else if (block.kind == StructuredOcr.Kind.TABLE) {
                HorizontalScrollView scroll = new HorizontalScrollView(getContext());
                scroll.setFillViewport(true);
                LinearLayout table = new LinearLayout(getContext());
                table.setOrientation(VERTICAL);
                int count = block.rows.get(0).size();
                int[] widths = new int[count];
                float tableTextSize = count >= 4 ? Math.max(13f, textSize - 2f) : textSize;
                android.graphics.Paint paint = new android.graphics.Paint();
                paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, tableTextSize, getResources().getDisplayMetrics()));
                for (int col = 0; col < count; col++) {
                    float largest = 0;
                    for (java.util.List<String> cells : block.rows) largest = Math.max(largest, paint.measureText(cells.get(col)));
                    widths[col] = Math.max(dp(42), Math.min(dp(156), Math.round(largest) + dp(18)));
                }
                for (int i = 0; i < block.rows.size(); i++) {
                    LinearLayout row = new LinearLayout(getContext());
                    row.setOrientation(HORIZONTAL);
                    for (int col = 0; col < count; col++) {
                        String cell = block.rows.get(i).get(col);
                        TextView v = text(cell, false);
                        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, tableTextSize);
                        v.setGravity(Gravity.CENTER);
                        v.setPadding(dp(5), dp(6), dp(5), dp(6));
                        v.setBackground(surface(i % 2 == 0));
                        row.addView(v, new LayoutParams(widths[col], LayoutParams.MATCH_PARENT));
                    }
                    table.addView(row, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
                }
                scroll.addView(table);
                addView(scroll, params);
            } else {
                boolean heading = block.kind == StructuredOcr.Kind.HEADING;
                TextView view = text(block.displayText(), heading);
                if (block.kind == StructuredOcr.Kind.PARAGRAPH) view.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_HIGH_QUALITY);
                if (heading) {
                    view.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize + 2);
                    view.setPadding(0, dp(6), 0, dp(3));
                } else if (block.kind == StructuredOcr.Kind.VERSE || block.kind == StructuredOcr.Kind.EQUATION) {
                    view.setBackground(surface(true));
                    view.setPadding(dp(10), dp(8), dp(10), dp(8));
                }
                addView(view, params);
            }
        }
    }
}
