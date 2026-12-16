package com.tridev.studysaathi.ui.widget;

import android.content.Context;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/** Inline preview works in an Activity and TYPE_APPLICATION_OVERLAY alike. */
public final class StructuredOcrAttachmentPreview extends LinearLayout {
    private final Button toggle;
    private final ScrollView scroll;
    private final StructuredOcrView content;
    private String name, text;
    public StructuredOcrAttachmentPreview(Context context) {
        super(context);
        setOrientation(VERTICAL);
        toggle = new Button(context);
        toggle.setAllCaps(false);
        addView(toggle, new LayoutParams(-1, -2));
        scroll = new ScrollView(context);
        content = new StructuredOcrView(context);
        int padding = Math.round(8 * getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, padding);
        scroll.addView(content);
        addView(scroll, new LayoutParams(-1, Math.round(144 * getResources().getDisplayMetrics().density)));
        scroll.setVisibility(GONE);
        setVisibility(GONE);
        toggle.setOnClickListener(v -> {
            boolean opening = scroll.getVisibility() != VISIBLE;
            if (opening) content.setText(text);
            scroll.setVisibility(opening ? VISIBLE : GONE);
            toggle.setText(opening ? "Hide document preview" : "Preview: " + name);
        });
    }
    public void show(String name, String text, boolean busy) {
        if (text == null || text.trim().isEmpty()) {
            this.name = null; this.text = null; content.setText("");
            scroll.setVisibility(GONE); setVisibility(GONE); return;
        }
        if (!text.equals(this.text) || !java.util.Objects.equals(name, this.name)) {
            this.name = name; this.text = text;
            content.setText(""); scroll.setVisibility(GONE);
            toggle.setText("Preview: " + name);
        }
        toggle.setEnabled(!busy);
        if (busy) {
            scroll.setVisibility(GONE);
            toggle.setText("Preview: " + name);
        }
        setVisibility(VISIBLE);
    }
}
