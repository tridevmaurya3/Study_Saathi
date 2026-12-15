package com.tridev.studysaathi;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

abstract class CompactStudyToolActivity extends AppCompatActivity {
    LinearLayout content;

    void openPage(String title) {
        LinearLayout page = column();
        page.setBackgroundResource(R.drawable.bg_app_soft_mix);
        LinearLayout header = row();
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(6), dp(4), dp(10), dp(4));
        header.setBackground(panel(R.color.ss_surface, R.color.ss_blue_border, 20));
        MaterialButton back = button("‹", false);
        back.setTextSize(24);
        back.setContentDescription("Back");
        back.setOnClickListener(v -> finish());
        header.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher_round);
        LinearLayout.LayoutParams logoParams = new LinearLayout.LayoutParams(dp(32), dp(32));
        logoParams.setMargins(dp(8), 0, dp(8), 0);
        header.addView(logo, logoParams);
        header.addView(label(getString(R.string.app_name), 17, true));
        LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(-1, -2);
        headerParams.setMargins(dp(12), dp(6), dp(12), 0);
        page.addView(header, headerParams);

        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        content = column();
        content.setPadding(dp(12), dp(9), dp(12), dp(12));
        scroll.addView(content);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
        add(content, label(title, 22, true));
    }

    LinearLayout column() {
        LinearLayout result = new LinearLayout(this);
        result.setOrientation(LinearLayout.VERTICAL);
        return result;
    }

    LinearLayout row() {
        return new LinearLayout(this);
    }

    void add(LinearLayout parent, View child) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(6);
        parent.addView(child, params);
    }

    void split(LinearLayout row, View... views) {
        for (View view : views) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
            if (row.getChildCount() > 0) params.setMarginStart(dp(5));
            row.addView(view, params);
        }
    }

    TextView label(String text, int size, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(getColor(R.color.ss_text_primary));
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    MaterialButton button(String text, boolean primary) {
        MaterialButton button = new MaterialButton(new ContextThemeWrapper(this,
                primary ? R.style.Widget_StudySaathi_Button_Primary
                        : R.style.Widget_StudySaathi_Button_Outlined));
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setCornerRadius(dp(15));
        button.setPadding(dp(6), dp(4), dp(6), dp(4));
        paintButton(button, primary);
        return button;
    }

    void paintButton(MaterialButton button, boolean selected) {
        button.setBackgroundTintList(ColorStateList.valueOf(getColor(
                selected ? R.color.ss_primary : R.color.ss_blue_soft)));
        button.setTextColor(getColor(selected ? R.color.ss_on_primary : R.color.ss_primary));
        button.setStrokeColor(ColorStateList.valueOf(getColor(R.color.ss_blue_border)));
        button.setStrokeWidth(selected ? 0 : dp(1));
    }

    GradientDrawable panel(int fill, int stroke, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(getColor(fill));
        background.setStroke(dp(1), getColor(stroke));
        background.setCornerRadius(dp(radius));
        return background;
    }

    BottomSheetDialog sheet(LinearLayout body) {
        body.setBackground(panel(R.color.ss_surface, R.color.ss_purple_border, 24));
        body.setPadding(dp(12), dp(12), dp(12), dp(8));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        dialog.setContentView(scroll);
        dialog.getBehavior().setState(
                com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        return dialog;
    }

    int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
