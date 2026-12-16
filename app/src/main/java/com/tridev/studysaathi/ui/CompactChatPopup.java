package com.tridev.studysaathi.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.function.IntConsumer;

/** Text-only, width-to-content popup anchored to its control. */
public final class CompactChatPopup {
    private CompactChatPopup() {}

    public static PopupWindow show(View anchor, View bounds, List<String> labels, int maxWidth,
                                   IntConsumer selected) {
        Context context = anchor.getContext();
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(context, 4), dp(context, 4), dp(context, 4), dp(context, 4));
        list.setBackground(shape(context, 0xfffbfdff, 0xffc8d9ee, 10));
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.addView(list);
        TextView measure = new TextView(context);
        measure.setTextSize(13);
        int width = dp(context, 96);
        for (String label : labels) width = Math.max(width,
                (int) Math.ceil(measure.getPaint().measureText(label)) + dp(context, 28));
        width = Math.min(width, maxWidth);
        int[] anchorAt = new int[2], boundsAt = new int[2];
        anchor.getLocationOnScreen(anchorAt); bounds.getLocationOnScreen(boundsAt);
        int below = boundsAt[1] + bounds.getHeight() - anchorAt[1] - anchor.getHeight();
        int above = anchorAt[1] - boundsAt[1];
        int desiredHeight = Math.min(dp(context, 8 + labels.size() * 36), dp(context, 260));
        boolean openAbove = below < desiredHeight && above > below;
        int height = Math.min(desiredHeight, Math.max(dp(context, 36), (openAbove ? above : below) - dp(context, 2)));
        PopupWindow popup = new PopupWindow(scroll, width, height, true);
        popup.setBackgroundDrawable(shape(context, Color.WHITE, Color.TRANSPARENT, 10));
        popup.setElevation(dp(context, 8));
        popup.setOutsideTouchable(true);
        popup.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
        for (int i = 0; i < labels.size(); i++) {
            final int index = i;
            TextView row = new TextView(context);
            row.setText(labels.get(i));
            row.setTextSize(13);
            row.setTextColor("Delete".equals(labels.get(i)) ? 0xffb54a50 : 0xff294a81);
            if ("Delete".equals(labels.get(i))) row.setBackground(
                    shape(context, 0xfffff2f2, Color.TRANSPARENT, 6));
            row.setSingleLine(true);
            row.setEllipsize(TextUtils.TruncateAt.END);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(context, 8), 0, dp(context, 8), 0);
            list.addView(row, new LinearLayout.LayoutParams(-1, dp(context, 35)));
            if (i < labels.size() - 1) {
                View divider = new View(context);
                divider.setBackgroundColor(0xffe0e9f5);
                list.addView(divider, new LinearLayout.LayoutParams(-1, dp(context, 1)));
            }
            row.setOnClickListener(v -> { popup.dismiss(); selected.accept(index); });
        }
        int left = Math.max(boundsAt[0], Math.min(anchorAt[0] + anchor.getWidth() - width,
                boundsAt[0] + bounds.getWidth() - width));
        popup.showAsDropDown(anchor, left - anchorAt[0],
                openAbove ? -anchor.getHeight() - height - dp(context, 2) : dp(context, 2), Gravity.LEFT);
        return popup;
    }

    public static GradientDrawable shape(Context context, int fill, int stroke, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(fill);
        background.setCornerRadius(dp(context, radius));
        if (stroke != Color.TRANSPARENT) background.setStroke(dp(context, 1), stroke);
        return background;
    }

    public static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
