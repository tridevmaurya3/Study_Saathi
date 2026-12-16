package com.tridev.studysaathi.ui.widget;

import android.content.Context;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/** Draft raw editor and read-only structured preview. The underlying input is never rewritten. */
public final class StructuredOcrEditor {
    private StructuredOcrEditor() {}
    public static LinearLayout wrap(Context context, EditText editor) {
        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        Button toggle = new Button(context);
        toggle.setAllCaps(false);
        toggle.setText("Structured preview");
        body.addView(toggle, new LinearLayout.LayoutParams(-1, -2));
        body.addView(editor, new LinearLayout.LayoutParams(-1, -2));
        ScrollView scroll = new ScrollView(context);
        StructuredOcrView preview = new StructuredOcrView(context);
        scroll.addView(preview);
        int height = Math.round(300 * context.getResources().getDisplayMetrics().density);
        body.addView(scroll, new LinearLayout.LayoutParams(-1, height));
        scroll.setVisibility(View.GONE);
        editor.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (scroll.getVisibility() == View.VISIBLE) preview.setText(s);
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });
        toggle.setOnClickListener(v -> {
            boolean show = scroll.getVisibility() != View.VISIBLE;
            if (show) preview.setText(editor.getText());
            editor.setVisibility(show ? View.GONE : View.VISIBLE);
            scroll.setVisibility(show ? View.VISIBLE : View.GONE);
            toggle.setText(show ? "Edit source text" : "Structured preview");
        });
        return body;
    }
}
