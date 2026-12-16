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
    public StructuredOcrView(Context context) { this(context, null); }
    public StructuredOcrView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
    }
    public void setText(CharSequence text) {
        raw = text == null ? "" : text.toString();
        render();
    }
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
        StructuredOcr.Document document = StructuredOcr.parse(raw);
        // Retain the existing bilingual contents recognition where it has evidence.
        boolean hasTable = false;
        for (StructuredOcr.Block block : document.blocks) if (block.kind == StructuredOcr.Kind.TABLE) hasTable = true;
        if (!hasTable) {
            for (com.tridev.studysaathi.ui.OcrReadingFormat.Block block : com.tridev.studysaathi.ui.OcrReadingFormat.parse(raw)) {
                if (block.kind == com.tridev.studysaathi.ui.OcrReadingFormat.Kind.CONTENTS) {
                    com.tridev.studysaathi.ui.OcrReadingView.render(this, raw, textSize);
                    return;
                }
            }
        }
        for (StructuredOcr.Block block : document.blocks) {
            LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            params.bottomMargin = dp(8);
            if (block.kind == StructuredOcr.Kind.TABLE) {
                HorizontalScrollView scroll = new HorizontalScrollView(getContext());
                scroll.setFillViewport(true);
                LinearLayout table = new LinearLayout(getContext());
                table.setOrientation(VERTICAL);
                int width = Math.max(dp(112), dp((int) (textSize * 6)));
                for (int i = 0; i < block.rows.size(); i++) {
                    LinearLayout row = new LinearLayout(getContext());
                    row.setOrientation(HORIZONTAL);
                    for (String cell : block.rows.get(i)) {
                        TextView v = text(cell, false);
                        v.setGravity(Gravity.CENTER_VERTICAL);
                        v.setPadding(dp(9), dp(8), dp(9), dp(8));
                        v.setBackground(surface(i % 2 == 0));
                        row.addView(v, new LayoutParams(width, LayoutParams.MATCH_PARENT));
                    }
                    table.addView(row, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
                }
                scroll.addView(table);
                addView(scroll, params);
            } else {
                boolean heading = block.kind == StructuredOcr.Kind.HEADING;
                TextView view = text(block.text, heading);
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
