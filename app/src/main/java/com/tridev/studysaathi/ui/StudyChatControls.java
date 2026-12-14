package com.tridev.studysaathi.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import com.tridev.studysaathi.R;

public final class StudyChatControls {
    private static final String PREFS = "study_chat_display";
    private static final String FONT = "chat_font_size";
    private static final int INK = 0xff253957;

    private StudyChatControls() {}

    public static int textSize(Context context) {
        int size = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(FONT, 16);
        return size == 14 || size == 18 || size == 20 ? size : 16;
    }

    public static void showTextSize(View anchor, Runnable changed) {
        Context context = anchor.getContext();
        LinearLayout content = surface(context);
        content.addView(label(context, "चैट का फ़ॉन्ट साइज़", 15));
        LinearLayout options = new LinearLayout(context);
        content.addView(options);
        PopupWindow popup = popup(content, 282);
        int[] sizes = {14, 16, 18, 20};
        String[] labels = {"छोटा", "सामान्य", "बड़ा", "बहुत बड़ा"};
        for (int i = 0; i < sizes.length; i++) {
            int size = sizes[i];
            TextView option = label(context, size + "\n" + labels[i], 12);
            option.setGravity(Gravity.CENTER);
            boolean selected = size == textSize(context);
            option.setBackground(shape(context, selected ? 0xff2454a7 : 0xffeef3fa, Color.TRANSPARENT, 10));
            if (selected) option.setTextColor(Color.WHITE);
            option.setSelected(selected);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(context, 58), 1);
            params.topMargin = dp(context, 8);
            params.setMarginEnd(dp(context, 3));
            options.addView(option, params);
            option.setOnClickListener(view -> {
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(FONT, size).apply();
                popup.dismiss();
                changed.run();
            });
        }
        popup.showAsDropDown(anchor, 0, dp(context, 4), Gravity.END);
    }

    public static final class Attachments extends LinearLayout {
        private final TextView anchor;
        private final Runnable clearAttachment;
        private final View remove;
        private java.util.function.Consumer<Boolean> visibilityListener;

        public Attachments(TextView anchor, Runnable photo, Runnable document,
                           Runnable voiceNote, Runnable clearAttachment) {
            super(anchor.getContext());
            this.anchor = anchor;
            this.clearAttachment = clearAttachment;
            setOrientation(VERTICAL);
            setPadding(dp(getContext(), 8), dp(getContext(), 7), dp(getContext(), 8), dp(getContext(), 5));
            setBackground(shape(getContext(), 0xfff7fbff, 0xffcbdcf1, 19));
            TextView title = label(getContext(), "सवाल के साथ जोड़ें", 14);
            title.setPadding(dp(getContext(), 7), 0, 0, 0);
            addView(title);
            addOption("फोटो", "कैमरा या गैलरी से", R.drawable.ic_study_attachment_photo, 0xffe6effd, photo);
            if (document != null) addOption("डॉक्यूमेंट", "फ़ाइल चुनें", R.drawable.ic_study_attachment_document, 0xffeee8f9, document);
            if (voiceNote != null) addOption("वॉइस नोट", "रिकॉर्ड करके जोड़ें", R.drawable.ic_overlay_mic_outline, 0xffdff2e9, voiceNote);
            remove = addOption("अटैचमेंट हटाएँ", "", 0, 0xffeef3fa, clearAttachment);
            close();
        }

        public void setVisibilityListener(java.util.function.Consumer<Boolean> listener) {
            visibilityListener = listener;
        }

        public void toggle(boolean hasAttachment) {
            if (getVisibility() == VISIBLE) {
                close();
            } else {
                remove.setVisibility(hasAttachment && clearAttachment != null ? VISIBLE : GONE);
                setVisibility(VISIBLE);
                if (visibilityListener != null) visibilityListener.accept(true);
                anchor.setText("×");
                anchor.setContentDescription("अटैचमेंट मेन्यू बंद करें");
            }
        }

        public void close() {
            setVisibility(GONE);
            if (visibilityListener != null) visibilityListener.accept(false);
            anchor.setText("＋");
            anchor.setContentDescription(getContext().getString(com.tridev.studysaathi.R.string.overlay_attach));
        }

        private View addOption(String title, String subtitle, int iconRes, int tint, Runnable action) {
            Context context = getContext();
            LinearLayout row = new LinearLayout(context);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(context, 8), dp(context, 3), dp(context, 8), dp(context, 3));
            row.setMinimumHeight(dp(context, 46));
            row.setBackground(shape(context, Color.WHITE, 0xffe4ebf4, 12));
            if (iconRes != 0) {
                android.widget.ImageView icon = new android.widget.ImageView(context);
                icon.setImageResource(iconRes);
                icon.setPadding(dp(context, 7), dp(context, 7), dp(context, 7), dp(context, 7));
                icon.setBackground(shape(context, tint, Color.TRANSPARENT, 9));
                row.addView(icon, new LinearLayout.LayoutParams(dp(context, 34), dp(context, 34)));
            }
            LinearLayout words = new LinearLayout(context);
            words.setOrientation(VERTICAL);
            words.setPadding(dp(context, 9), 0, 0, 0);
            words.addView(label(context, title, 14));
            if (!subtitle.isEmpty()) words.addView(label(context, subtitle, 11));
            row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(label(context, "→", 19));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.topMargin = dp(context, 4);
            addView(row, params);
            row.setContentDescription(subtitle.isEmpty() ? title : title + ", " + subtitle);
            row.setFocusable(true);
            row.setOnClickListener(view -> {
                close();
                if (action != null) action.run();
            });
            return row;
        }
    }

    private static LinearLayout surface(Context context) {
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10));
        content.setBackground(shape(context, 0xfff7fbff, 0xffcbdcf1, 18));
        return content;
    }

    private static PopupWindow popup(View content, int width) {
        Context context = content.getContext();
        PopupWindow popup = new PopupWindow(content, Math.min(dp(context, width),
                context.getResources().getDisplayMetrics().widthPixels - dp(context, 24)), -2, true);
        popup.setBackgroundDrawable(shape(context, 0xfff7fbff, 0xffcbdcf1, 18));
        popup.setElevation(dp(context, 8));
        popup.setOutsideTouchable(true);
        return popup;
    }

    private static TextView label(Context context, String text, int size) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(INK);
        return view;
    }

    private static GradientDrawable shape(Context context, int fill, int edge, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(context, radius));
        drawable.setStroke(dp(context, 1), edge);
        return drawable;
    }

    private static int dp(Context context, int size) {
        return Math.round(size * context.getResources().getDisplayMetrics().density);
    }
}
