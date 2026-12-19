package com.tridev.studysaathi.ui.widget;

import android.content.Context;
import android.view.Gravity;
import android.widget.LinearLayout;
import androidx.appcompat.widget.PopupMenu;
import android.widget.TextView;
import android.text.TextUtils;
import com.tridev.studysaathi.R;
import androidx.core.content.ContextCompat;
import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;
import java.util.function.Consumer;
import java.util.function.Function;

/** Two compact, equally weighted dropdowns; never changes the underlying book order. */
public final class CompactListFilters<T> {
    private final String allLabel;
    private final Function<T, String> title;
    private final Consumer<List<T>> onChange;
    private final TextView filter, order;
    private List<T> source = new ArrayList<>();
    private String selected;
    private int sort;

    public CompactListFilters(LinearLayout row, String allLabel, Function<T,String> title,
                              Consumer<List<T>> onChange) {
        this.allLabel = allLabel;
        this.title = title;
        this.onChange = onChange;
        filter = addControl(row, allLabel);
        order = addControl(row, "Book order");
        filter.setOnClickListener(v -> {
            PopupMenu menu = new PopupMenu(row.getContext(), filter);
            menu.getMenu().add(allLabel).setOnMenuItemClickListener(i -> {
                selected = null; refresh(); return true;
            });
            java.util.LinkedHashSet<String> labels = new java.util.LinkedHashSet<>();
            for (T item : source) labels.add(title.apply(item));
            for (String label : labels) menu.getMenu().add(label).setOnMenuItemClickListener(i -> {
                selected = label; refresh(); return true;
            });
            menu.show();
        });
        order.setOnClickListener(v -> {
            PopupMenu menu = new PopupMenu(row.getContext(), order);
            String[] choices = {"Book order", "A–Z", "Z–A"};
            for (int i=0;i<choices.length;i++) {
                final int value=i;
                menu.getMenu().add(choices[i]).setOnMenuItemClickListener(item -> {
                    sort=value; refresh(); return true;
                });
            }
            menu.show();
        });
    }

    public void submit(List<T> items) {
        source = new ArrayList<>(items);
        if (selected != null && source.stream().noneMatch(item -> selected.equals(title.apply(item)))) selected = null;
        refresh();
    }

    private void refresh() {
        filter.setText((selected == null ? allLabel : selected) + " ▾");
        order.setText((sort == 1 ? "A–Z" : sort == 2 ? "Z–A" : "Book order") + " ▾");
        List<T> visible = new ArrayList<>();
        for (T item : source) if (selected == null || selected.equals(title.apply(item))) visible.add(item);
        if (sort != 0) {
            Comparator<T> comparator = Comparator.comparing(title, String.CASE_INSENSITIVE_ORDER);
            visible.sort(sort == 1 ? comparator : comparator.reversed());
        }
        onChange.accept(visible);
    }

    private TextView addControl(LinearLayout row, String label) {
        Context context = row.getContext();
        TextView text = new TextView(context);
        text.setText(label + " ▾");
        text.setContentDescription(label);
        text.setGravity(Gravity.CENTER_VERTICAL);
        text.setTextSize(13);
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        text.setTextColor(ContextCompat.getColor(context,R.color.ss_text_primary));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(ContextCompat.getColor(context,R.color.ss_surface));
        bg.setCornerRadius(dp(context,12));
        bg.setStroke(dp(context,1), ContextCompat.getColor(context,R.color.ss_blue_border));
        text.setBackground(bg);
        text.setPadding(dp(context,10),0,dp(context,10),0);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0,dp(context,48),1);
        params.setMarginEnd(dp(context,4));
        row.addView(text,params);
        return text;
    }

    private static int dp(Context context,int value) {
        return Math.round(context.getResources().getDisplayMetrics().density * value);
    }
}
