package com.tridev.studysaathi.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import com.tridev.studysaathi.R;

/** Displays approved OCR with compact, theme-matched sections and selectable text. */
public final class OcrReadingView {
    private OcrReadingView() {}
    public static void render(LinearLayout root, String source, float size) {
        root.removeAllViews();
        Context c = root.getContext();
        for (OcrReadingFormat.Block block : OcrReadingFormat.parse(source)) {
            switch (block.kind) {
                case CONTENTS:
                    LinearLayout row = new LinearLayout(c);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(c, 8), dp(c, 4), dp(c, 8), dp(c, 4));
                    LinearLayout title = new LinearLayout(c);
                    title.setOrientation(LinearLayout.VERTICAL);
                    title.addView(label(c, block.text, size, true, R.color.ss_text_primary));
                    title.addView(label(c, block.detail, Math.max(12, size - 4), false, R.color.ss_text_secondary));
                    row.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
                    TextView number = label(c, block.number, size, true, R.color.ss_primary);
                    number.setPadding(dp(c, 10), 0, 0, 0);
                    row.addView(number);
                    root.addView(row);
                    View separator = new View(c);
                    separator.setBackgroundColor(ContextCompat.getColor(c, R.color.ss_outline));
                    root.addView(separator, new LinearLayout.LayoutParams(-1, dp(c, 1)));
                    break;
                case HEADING:
                    LinearLayout header = new LinearLayout(c);
                    header.setOrientation(LinearLayout.VERTICAL);
                    header.setPadding(dp(c, 9), dp(c, 6), dp(c, 9), dp(c, 6));
                    header.setBackground(background(c, R.color.ss_blue_soft));
                    header.addView(label(c, block.text, size + 2, true, R.color.ss_text_primary));
                    if (!block.detail.isEmpty()) header.addView(label(c, block.detail, Math.max(12, size - 4), false, R.color.ss_text_secondary));
                    add(root, header, 8);
                    break;
                case PAGE:
                    TextView page = label(c, block.text, Math.max(12, size - 5), false, R.color.ss_text_secondary);
                    page.setBackground(background(c, R.color.ss_surface_soft));
                    page.setPadding(dp(c, 8), dp(c, 5), dp(c, 8), dp(c, 5));
                    add(root, page, 8);
                    break;
                case VERSE:
                    TextView verse = label(c, block.text, size, true, R.color.ss_text_primary);
                    verse.setPadding(dp(c, 8), dp(c, 5), dp(c, 8), dp(c, 5));
                    verse.setBackground(background(c, R.color.ss_blue_soft));
                    if (block.number.isEmpty()) {
                        add(root, verse, 3);
                    } else {
                        LinearLayout verseRow = new LinearLayout(c);
                        verseRow.setGravity(Gravity.TOP);
                        TextView marker = label(c, block.number, size, true, R.color.ss_primary);
                        marker.setBackground(background(c, R.color.ss_blue_soft));
                        marker.setPadding(dp(c, 7), dp(c, 4), dp(c, 7), dp(c, 4));
                        LinearLayout.LayoutParams markerParams = new LinearLayout.LayoutParams(-2, -2);
                        markerParams.rightMargin = dp(c, 5);
                        verseRow.addView(marker, markerParams);
                        verseRow.addView(verse, new LinearLayout.LayoutParams(0, -2, 1));
                        add(root, verseRow, 3);
                    }
                    break;
                case MEANING:
                    TextView meaning = label(c, block.text, size, false, R.color.ss_text_primary);
                    java.util.regex.Matcher prefix = java.util.regex.Pattern.compile(
                            "^(अर्थ|भावार्थ|Meaning|Translation)\\s*[:：ः—–-]?", java.util.regex.Pattern.CASE_INSENSITIVE)
                            .matcher(block.text);
                    if (prefix.find()) {
                        android.text.SpannableString styled = new android.text.SpannableString(block.text);
                        styled.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), 0, prefix.end(), 0);
                        styled.setSpan(new android.text.style.ForegroundColorSpan(ContextCompat.getColor(c, R.color.ss_primary)),
                                0, prefix.end(), 0);
                        meaning.setText(styled);
                    }
                    meaning.setPadding(dp(c, 6), dp(c, 2), dp(c, 6), dp(c, 2));
                    add(root, meaning, 1);
                    break;
                default:
                    TextView text = label(c, block.text, size, false, R.color.ss_text_primary);
                    text.setPadding(dp(c, 6), dp(c, 2), dp(c, 6), dp(c, 2));
                    add(root, text, 1);
            }
        }
    }
    private static TextView label(Context c, String text, float size, boolean bold, int color) {
        TextView t = new TextView(c);
        t.setText(com.tridev.studysaathi.ui.widget.LearningTextSpans.render(com.tridev.studysaathi.data.ai.LearningDisplayText.clean(text))); t.setTextSize(size); t.setTextColor(ContextCompat.getColor(c, color));
        t.setTextIsSelectable(true);
        t.setLineSpacing(dp(c, 2), 1f);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }
    private static void add(LinearLayout root, View child, int margin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(root.getContext(), margin);
        root.addView(child, p);
    }
    private static GradientDrawable background(Context c, int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(ContextCompat.getColor(c, color)); d.setCornerRadius(dp(c, 10)); return d;
    }
    private static int dp(Context c, int n) { return Math.round(n * c.getResources().getDisplayMetrics().density); }
}
