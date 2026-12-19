package com.tridev.studysaathi.ui;

import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.graphics.ColorUtils;
import androidx.drawerlayout.widget.DrawerLayout;

import com.google.android.material.button.MaterialButton;
import com.tridev.studysaathi.R;

public final class StudyDrawerStyle {
    private static final String ROW_TAG = "study_drawer_row_";
    private static final int[] ACCENTS = {
            0xff0f6cbd, 0xff006d60, 0xff6b4fa1, 0xffa52b5d, 0xffa54b12, 0xff805500,
            0xff116d25, 0xff5054b2, 0xff315f83
    };
    private static final int[] TINTS = {
            0xffe8f3fc, 0xffe0f2f1, 0xfff2edfa, 0xfffceef4, 0xfffff1e8, 0xfffff4ce,
            0xffeaf7ee, 0xffeeeffd, 0xffeef6fd
    };

    private StudyDrawerStyle() {}

    public static void apply(DrawerLayout host, ViewGroup drawer) {
        int surface = host.getContext().getColor(R.color.ss_surface);
        float radius = StudyPageChrome.dp(host.getContext(), 22);
        DrawerLayout.LayoutParams drawerParams = (DrawerLayout.LayoutParams) drawer.getLayoutParams();
        boolean onLeft = (androidx.core.view.GravityCompat.getAbsoluteGravity(
                drawerParams.gravity, host.getLayoutDirection()) & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.LEFT;
        GradientDrawable background = new GradientDrawable();
        background.setColor(surface);
        background.setCornerRadii(!onLeft
                ? new float[]{radius, radius, 0, 0, 0, 0, radius, radius}
                : new float[]{0, 0, radius, radius, radius, radius, 0, 0});
        drawer.setBackground(background);
        // The inner content stays clear of the rounded corners.
        host.setScrimColor(0x38000000);
        ViewGroup.LayoutParams params = drawer.getLayoutParams();
        int maximum = StudyPageChrome.dp(host.getContext(), 320);
        host.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            int width = Math.min(maximum, Math.round((r - l) * .88f));
            if (width > 0 && params.width != width) {
                params.width = width;
                drawer.setLayoutParams(params);
            }
        });
        styleRows(drawer, surface);
    }

    private static void styleRows(ViewGroup group, int surface) {
        for (int childIndex = 0; childIndex < group.getChildCount(); childIndex++) {
            View child = group.getChildAt(childIndex);
            if (child instanceof MaterialButton && child.getTag() instanceof String
                    && ((String) child.getTag()).startsWith(ROW_TAG)) {
                int color = Integer.parseInt(((String) child.getTag()).substring(ROW_TAG.length()));
                styleButton((MaterialButton) child, surface, color);
            } else if (child instanceof ViewGroup) {
                styleRows((ViewGroup) child, surface);
            } else if (child instanceof TextView && "study_drawer_section".equals(child.getTag())) {
                TextView label = (TextView) child;
                label.setTextColor(label.getContext().getColor(R.color.ss_primary));
                label.setTextSize(13);
            }
        }
    }

    private static void styleButton(MaterialButton button, int surface, int color) {
        int accent = ACCENTS[color];
        int fill = ColorUtils.blendARGB(surface, TINTS[color], .52f);
        if (ColorUtils.calculateLuminance(surface) < .2) {
            accent = ColorUtils.blendARGB(accent, 0xffffffff, .55f);
            fill = ColorUtils.blendARGB(surface, accent, .1f);
        }
        button.setBackgroundTintList(ColorStateList.valueOf(fill));
        button.setStrokeColor(ColorStateList.valueOf(ColorUtils.blendARGB(surface, accent, .38f)));
        button.setStrokeWidth(StudyPageChrome.dp(button.getContext(), 1));
        button.setCornerRadius(StudyPageChrome.dp(button.getContext(), 14));
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setMinHeight(StudyPageChrome.dp(button.getContext(), 52));
        button.setTextSize(13);
        button.setTextColor(accent);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        int pad = StudyPageChrome.dp(button.getContext(), 10);
        button.setIconSize(StudyPageChrome.dp(button.getContext(), 19));
        button.setIconPadding(pad);
        if (button.getId() == R.id.buttonDrawerOpenFamilyHub) {
            button.setIconTint(null);
            button.setIconSize(StudyPageChrome.dp(button.getContext(), 26));
        } else {
            button.setIconTint(ColorStateList.valueOf(accent));
        }
        Drawable chevron = AppCompatResources
                .getDrawable(button.getContext(), R.drawable.ic_study_chevron).mutate();
        chevron.setTint(button.getContext().getColor(R.color.ss_text_secondary));
        int end = StudyPageChrome.dp(button.getContext(), 8);
        boolean rtl = button.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        button.setForeground(new InsetDrawable(chevron, rtl ? end : 0, 0, rtl ? 0 : end, 0));
        button.setForegroundGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        button.setPaddingRelative(pad, 0, StudyPageChrome.dp(button.getContext(), 38), 0);
    }
}
