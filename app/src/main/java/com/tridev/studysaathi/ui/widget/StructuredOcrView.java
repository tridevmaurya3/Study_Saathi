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
    private java.util.List<VisualPart> sourceParts = java.util.Collections.emptyList();
    private boolean showSavedText;
    private int detectedFigures;
    private static final class VisualPart {
        final android.graphics.Bitmap image;
        final String text;
        final boolean figure;
        VisualPart(android.graphics.Bitmap image, String text, boolean figure) {
            this.image=image; this.text=text; this.figure=figure;
        }
    }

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
        sourceParts = java.util.Collections.emptyList(); showSavedText=false;
        render();
    }
    /** Recognize text outside verified figure regions rather than drawing inferred figures.
     * Ambiguous layouts retain both the original image and the saved OCR. */
    public void setSourcePage(String path) {
        final int generation = ++visualGeneration;
        sourceParts=java.util.Collections.emptyList(); showSavedText=false;
        visualMissing=false; visualPending=false; detectedFigures=0;
        
        final boolean clocks = com.tridev.studysaathi.data.content.structured.SourceCircleRegions.needsSourceVisual(raw);
        final boolean captions = StructuredOcr.parse(raw).blocks.stream()
                .anyMatch(block -> block.kind == StructuredOcr.Kind.CAPTION);
        if (!clocks && !captions) { render(); return; }
        visualPending=true; render();
        final Context app=getContext().getApplicationContext();
        VISUAL_WORKER.execute(() -> {
            java.util.List<VisualPart> parts=new java.util.ArrayList<>();
            int count=0;
            android.graphics.Bitmap page=null;
            try {
                java.io.File source=com.tridev.studysaathi.data.content.storage.DigitalChapterFiles.localScan(app,path);
                android.graphics.Bitmap diagram=com.tridev.studysaathi.data.content.storage.DigitalChapterFiles.readDiagram(app,path);
                if(diagram!=null) {
                    parts.add(new VisualPart(diagram,"",true)); count=1;
                } else {
                android.graphics.BitmapFactory.Options opts=new android.graphics.BitmapFactory.Options();
                opts.inJustDecodeBounds=true;
                android.graphics.BitmapFactory.decodeFile(source.getAbsolutePath(),opts);
                opts.inSampleSize=1;
                while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>3200)opts.inSampleSize*=2;
                opts.inJustDecodeBounds=false;
                page=android.graphics.BitmapFactory.decodeFile(source.getAbsolutePath(),opts);
                if(page!=null){
                    {
                        int w=600,h=Math.round(page.getHeight()*600f/page.getWidth());
                        if(clocks&&h>=200&&h<=1600){
                            android.graphics.Bitmap scaled=android.graphics.Bitmap.createScaledBitmap(page,w,h,true);
                            int[] pixels=new int[w*h];scaled.getPixels(pixels,0,w,0,0,w,h);
                            java.util.List<com.tridev.studysaathi.data.content.structured.SourceCircleRegions.Circle> circles=
                                    com.tridev.studysaathi.data.content.structured.SourceCircleRegions.detect(pixels,w,h);
                            if(scaled!=page)scaled.recycle();
                            java.util.List<com.tridev.studysaathi.data.content.structured.SourceFigureLayout.Band> rows=
                                    com.tridev.studysaathi.data.content.structured.SourceFigureLayout.rows(circles,w,h,pixels);
                            if(!rows.isEmpty()){
                                int previous=0;
                                for(com.tridev.studysaathi.data.content.structured.SourceFigureLayout.Band row:rows){
                                    int top=Math.round(row.top*page.getHeight()/(float)h);
                                    int bottom=Math.round(row.bottom*page.getHeight()/(float)h);
                                    addRegion(parts,page,previous,top,false);
                                    addRegion(parts,page,top,bottom,true);
                                    previous=bottom;count+=row.count;
                                }
                                addRegion(parts,page,previous,page.getHeight(),false);
                            }
                        }
                    }
                    if(parts.isEmpty()) {
                        // No safe spatial match: do not hide the saved digital text or invent labels.
                        parts.add(new VisualPart(page,"",true));page=null;
                    }
                }
                }
            } catch(Exception unavailable) { for(VisualPart part:parts)if(part.image!=null)part.image.recycle();parts.clear();count=0; }
            finally { if(page!=null)page.recycle(); }
            final int figures=count;
            post(() -> {
                if(generation!=visualGeneration){for(VisualPart part:parts)if(part.image!=null)part.image.recycle();return;}
                sourceParts=parts;detectedFigures=figures;visualPending=false;visualMissing=parts.isEmpty();
                render();
            });
        });
    }
    private static void addRegion(java.util.List<VisualPart> parts,android.graphics.Bitmap page,int top,int bottom,boolean figure) {
        if(!figure || bottom<=top)return;
        android.graphics.Bitmap crop=android.graphics.Bitmap.createBitmap(page,0,top,page.getWidth(),bottom-top);
        if(crop==page)crop=page.copy(android.graphics.Bitmap.Config.ARGB_8888,false);
        parts.add(new VisualPart(crop,"",true));
    }
    private void addOriginal(android.graphics.Bitmap bitmap) {
        android.widget.ImageView picture=new android.widget.ImageView(getContext());
        picture.setAdjustViewBounds(true);picture.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        picture.setImageBitmap(bitmap);picture.setContentDescription("Original scan region");
        LayoutParams lp=new LayoutParams(-1,-2);lp.bottomMargin=dp(3);addView(picture,lp);
    }
    private void savedTextToggle() {
        TextView toggle=text(showSavedText?"Hide saved OCR":"Show saved OCR for comparison",true);
        toggle.setTextColor(color(R.color.ss_primary));toggle.setTextSize(14);
        toggle.setPadding(0,dp(5),0,dp(5));toggle.setMinHeight(dp(40));toggle.setGravity(Gravity.CENTER_VERTICAL);toggle.setFocusable(true);toggle.setOnClickListener(v->{showSavedText=!showSavedText;render();});
        addView(toggle,new LayoutParams(-1,-2));
        if(showSavedText)addView(text(raw,false),new LayoutParams(-1,-2));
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
        view.setText(LearningTextSpans.render(value));
        view.setTextColor(color(R.color.ss_text_primary));
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize);
        view.setTextIsSelectable(true);
        view.setLineSpacing(dp(2), 1.08f);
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
    private GradientDrawable tinted(int background,int border) {
        GradientDrawable drawable=new GradientDrawable();
        drawable.setColor(color(background));drawable.setStroke(dp(1),color(border));drawable.setCornerRadius(dp(12));
        return drawable;
    }
    private void emphasizeLabel(TextView view,String value,int ink) {
        int split=value.indexOf(':');
        if(split<0)split=value.indexOf('：');
        if(split<0 && value.length()<=60)split=value.length()-1;
        if(split<0||split>60)return;
        android.text.SpannableString styled=new android.text.SpannableString(view.getText());
        value=styled.toString();
        split=value.indexOf(':'); if(split<0)split=value.indexOf('：');
        if(split<0 && value.length()<=60)split=value.length()-1;
        if(split<0||split>60)return;
        styled.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),0,split+1,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        styled.setSpan(new android.text.style.ForegroundColorSpan(color(ink)),0,split+1,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        view.setText(styled);
    }
    private void render() {
        removeAllViews();
        if (rawMode) { TextView original=text("", false); original.setText(com.tridev.studysaathi.data.ai.LearningDisplayText.clean(raw)); addView(original, new LayoutParams(-1, -2)); return; }
        // Saved/accepted transcription is always the primary text; never re-OCR a crop to replace it.
        renderText(raw);
        if (visualPending) {
            TextView note=text("Loading original illustration…",false);
            note.setTextSize(12);note.setTextColor(color(R.color.ss_text_secondary));addView(note);
        } else if(!sourceParts.isEmpty() && detectedFigures>0) {
            TextView title=text("Original illustrations",true);
            title.setTextColor(color(R.color.ss_secondary));title.setTextSize(15);addView(title);
            for(VisualPart part:sourceParts)if(part.figure)addOriginal(part.image);
        } else if(!sourceParts.isEmpty()) {
            TextView toggle=text(showSavedText?"Hide original scan":"View original scan / illustrations",true);
            toggle.setTextColor(color(R.color.ss_primary));toggle.setTextSize(14);toggle.setMinHeight(dp(40));
            toggle.setGravity(Gravity.CENTER_VERTICAL);toggle.setFocusable(true);
            toggle.setOnClickListener(v->{showSavedText=!showSavedText;render();});addView(toggle);
            if(showSavedText)for(VisualPart part:sourceParts)addOriginal(part.image);
        } else if(visualMissing) {
            TextView note=text("Original illustration unavailable on this device.",false);
            note.setTextSize(12);addView(note);
        }
    }
    private void renderText(String raw) { renderText(raw, false); }
    private void addSourceStatus() {
        TextView status=text("Digital text · check against source",false);
        status.setTextSize(13);status.setTextColor(color(R.color.ss_text_secondary));
        LayoutParams lp=new LayoutParams(-1,-2);lp.bottomMargin=dp(4);addView(status,lp);
    }
    private void renderText(String raw, boolean sourceStatus) {
        raw = com.tridev.studysaathi.data.ai.LearningDisplayText.clean(raw);
        String clean = raw.trim();
        String readable = (clean.startsWith("[") || clean.startsWith("{"))
                && (clean.contains("\"question\"") || clean.contains("\"question_hindi\"") || clean.contains("\"BOOK_PAGE_OCR\""))
                ? com.tridev.studysaathi.data.content.structured.ExercisePresentation.display(clean) : raw;
        StructuredOcr.Document document = StructuredOcr.parse(readable);
        // Retain the existing bilingual contents recognition where it has evidence.
        boolean hasTable = false;
        for (StructuredOcr.Block block : document.blocks) if (block.kind == StructuredOcr.Kind.TABLE || block.kind == StructuredOcr.Kind.CLOCKS || block.kind == StructuredOcr.Kind.QUESTION || block.kind == StructuredOcr.Kind.OPTIONS || block.kind == StructuredOcr.Kind.ACTIVITY || block.kind == StructuredOcr.Kind.NOTE || block.kind == StructuredOcr.Kind.DEFINITION) hasTable = true;
        if (!hasTable) {
            for (com.tridev.studysaathi.ui.OcrReadingFormat.Block block : com.tridev.studysaathi.ui.OcrReadingFormat.parse(readable)) {
                if (block.kind == com.tridev.studysaathi.ui.OcrReadingFormat.Kind.CONTENTS) {
                    LinearLayout contents=new LinearLayout(getContext());
                    contents.setOrientation(VERTICAL);
                    com.tridev.studysaathi.ui.OcrReadingView.render(contents, readable, textSize);
                    if(sourceStatus)addSourceStatus();
                    addView(contents,new LayoutParams(-1,-2));
                    return;
                }
            }
        }
        boolean statusPending=sourceStatus;
        for (StructuredOcr.Block block : document.blocks) {
            if(statusPending && block.kind != StructuredOcr.Kind.HEADING) {
                addSourceStatus();statusPending=false;
            }
            LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            params.bottomMargin = dp(5);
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
            } else if (block.kind == StructuredOcr.Kind.OPTIONS) {
                LinearLayout group=new LinearLayout(getContext());
                group.setOrientation(VERTICAL);
                for(java.util.List<String> options:block.rows) {
                    // Keep long options on their own line, but group compact peers in two columns.
                    boolean two=options.size()==2 && options.get(0).length()<=32 && options.get(1).length()<=32;
                    LinearLayout row=new LinearLayout(getContext());row.setOrientation(two?HORIZONTAL:VERTICAL);
                    for(String option:options) {
                        TextView view=text(option,false);
                        view.setBackground(tinted(R.color.ss_surface_soft,R.color.ss_outline));
                        view.setPadding(dp(9),dp(8),dp(9),dp(8));
                        LayoutParams p=new LayoutParams(two?0:-1,-2,two?1f:0f);
                        p.setMargins(dp(2),dp(2),dp(2),dp(2));row.addView(view,p);
                    }
                    group.addView(row,new LayoutParams(-1,-2));
                }
                addView(group,params);
            } else {
                boolean heading = block.kind == StructuredOcr.Kind.HEADING;
                TextView view = text(block.readingText(), heading);
                view.setLineSpacing(dp(3),1.12f);
                if (block.kind == StructuredOcr.Kind.PARAGRAPH) {
                    view.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_HIGH_QUALITY);
                    params.bottomMargin=dp(8);
                }
                if (heading) {
                    view.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize + 2);
                    view.setTextColor(color(R.color.ss_primary));
                    view.setBackground(tinted(R.color.ss_blue_soft,R.color.ss_blue_border));
                    view.setPadding(dp(10),dp(8),dp(10),dp(8));
                    params.topMargin=dp(5);
                } else if (block.kind == StructuredOcr.Kind.QUESTION) {
                    view.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
                    view.setBackground(tinted(R.color.ss_blue_soft,R.color.ss_blue_border));
                    view.setPadding(dp(10),dp(8),dp(10),dp(8));
                } else if (block.kind == StructuredOcr.Kind.NOTE || block.kind == StructuredOcr.Kind.ACTIVITY) {
                    view.setBackground(tinted(R.color.ss_yellow_soft,R.color.ss_yellow_border));
                    view.setPadding(dp(10),dp(8),dp(10),dp(8));
                    emphasizeLabel(view,block.readingText(),R.color.ss_tertiary);
                } else if (block.kind == StructuredOcr.Kind.DEFINITION) {
                    view.setBackground(tinted(R.color.ss_teal_soft,R.color.ss_teal_border));
                    view.setPadding(dp(10),dp(8),dp(10),dp(8));
                    emphasizeLabel(view,block.readingText(),R.color.ss_secondary);
                } else if (block.kind == StructuredOcr.Kind.VERSE) {
                    view.setBackground(tinted(R.color.ss_yellow_soft,R.color.ss_yellow_border));
                    view.setPadding(dp(10),dp(10),dp(10),dp(10));view.setGravity(Gravity.CENTER);
                } else if (block.kind == StructuredOcr.Kind.EQUATION) {
                    view.setBackground(tinted(R.color.ss_purple_soft,R.color.ss_purple_border));
                    view.setPadding(dp(10),dp(10),dp(10),dp(10));view.setGravity(Gravity.CENTER);
                } else if (block.kind == StructuredOcr.Kind.CAPTION) {
                    view.setTextColor(color(R.color.ss_text_secondary));view.setTextSize(Math.max(12f,textSize-2f));
                    view.setGravity(Gravity.CENTER);
                } else if (block.kind == StructuredOcr.Kind.LIST) {
                    view.setPadding(dp(6),dp(2),0,dp(2));
                }
                addView(view, params);
            }
        }
        if(statusPending)addSourceStatus();
    }
}


