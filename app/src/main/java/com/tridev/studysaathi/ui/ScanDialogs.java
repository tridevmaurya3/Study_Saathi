package com.tridev.studysaathi.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tridev.studysaathi.R;

/** Compact app-themed dialogs shared by scanner and review. */
public final class ScanDialogs {
    private ScanDialogs() {}
    public static LinearLayout body(Context context) {
        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = ScanPageUi.dp(context, 16);
        body.setPadding(pad, pad, pad, pad);
        return body;
    }
    public static TextView label(Context c, String value, int size, boolean bold) {
        TextView t = new TextView(c);
        t.setText(value); t.setTextSize(size);
        t.setTextColor(ContextCompat.getColor(c, R.color.ss_text_primary));
        if (bold) t.setTypeface(null, android.graphics.Typeface.BOLD);
        return t;
    }
    public static void heading(LinearLayout body, String title, String subtitle) {
        TextView t = label(body.getContext(), title, 20, true);
        t.setTextColor(ContextCompat.getColor(body.getContext(), R.color.ss_primary));
        body.addView(t);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = label(body.getContext(), subtitle, 12, false);
            s.setTextColor(ContextCompat.getColor(body.getContext(), R.color.ss_text_secondary));
            body.addView(s);
        }
    }
    public static void divider(LinearLayout body) {
        View line = new View(body.getContext());
        line.setBackgroundColor(ContextCompat.getColor(body.getContext(), R.color.ss_outline));
        body.addView(line, new LinearLayout.LayoutParams(-1, ScanPageUi.dp(body.getContext(), 1)));
    }
    public static AlertDialog create(Activity activity, LinearLayout body) {
        android.widget.ScrollView scroll = new android.widget.ScrollView(activity);
        scroll.addView(body);
        return new MaterialAlertDialogBuilder(activity).setView(scroll).create();
    }
    public static void show(AlertDialog dialog, Context c) {
        dialog.show();
        if (dialog.getWindow() != null) {
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(ContextCompat.getColor(c, R.color.ss_surface));
            bg.setCornerRadius(ScanPageUi.dp(c, 18));
            bg.setStroke(ScanPageUi.dp(c, 1), ContextCompat.getColor(c, R.color.ss_outline));
            dialog.getWindow().setBackgroundDrawable(bg);
            int screen = c.getResources().getDisplayMetrics().widthPixels;
            dialog.getWindow().setLayout(Math.min(screen - ScanPageUi.dp(c, 32), ScanPageUi.dp(c, 440)), -2);
        }
    }
    public static MaterialButton button(Context c, String title, boolean filled) {
        MaterialButton b = new MaterialButton(c, null, filled
                ? com.google.android.material.R.attr.materialButtonStyle
                : com.google.android.material.R.attr.materialButtonOutlinedStyle);
        b.setText(title); b.setAllCaps(false); b.setSingleLine();
        b.setCornerRadius(ScanPageUi.dp(c, 22));
        return b;
    }
    public static void choice(LinearLayout body, String title, String subtitle, Runnable action) {
        Context c = body.getContext();
        LinearLayout row = new LinearLayout(c);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(0, ScanPageUi.dp(c, 10), 0, ScanPageUi.dp(c, 10));
        LinearLayout text = new LinearLayout(c);
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(label(c, title, 14, true));
        TextView sub = label(c, subtitle, 12, false);
        sub.setTextColor(ContextCompat.getColor(c, R.color.ss_text_secondary));
        text.addView(sub);
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        TextView arrow = label(c, "›", 22, true);
        arrow.setTextColor(ContextCompat.getColor(c, R.color.ss_primary));
        row.addView(arrow);
        row.setOnClickListener(v -> action.run());
        body.addView(row, new LinearLayout.LayoutParams(-1, -2));
        divider(body);
    }
}
