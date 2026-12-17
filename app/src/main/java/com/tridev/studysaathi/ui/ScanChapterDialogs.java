package com.tridev.studysaathi.ui;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import android.app.Dialog;
import androidx.core.content.ContextCompat;
import com.tridev.studysaathi.R;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterEntity;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Themed chapter assignment dialogs. Selection retains the exact database row ID. */
public final class ScanChapterDialogs {
    private ScanChapterDialogs() {}

    public static void select(Activity activity, List<SchoolBookChapterEntity> chapters,
            long currentId, String subject, Consumer<SchoolBookChapterEntity> onSelect) {
        LinearLayout root = column(activity);
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(root);
        header(root, dialog, R.drawable.ic_study_book, "Select Chapter",
                subject == null || subject.trim().isEmpty() ? "Existing chapters" : subject + " · Existing chapters");
        LinearLayout content = column(activity);
        content.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 8));
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout searchRow = new LinearLayout(activity);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setPadding(dp(activity, 10), 0, dp(activity, 8), 0);
        searchRow.setBackground(shape(activity, R.color.ss_surface_soft, 12, R.color.ss_outline));
        searchRow.addView(icon(activity, R.drawable.ic_study_history_search, R.color.ss_text_secondary),
                new LinearLayout.LayoutParams(dp(activity, 22), dp(activity, 22)));
        EditText search = new EditText(activity);
        search.setSingleLine(true);
        search.setTextSize(14);
        search.setTextColor(color(activity, R.color.ss_text_primary));
        search.setHintTextColor(color(activity, R.color.ss_text_secondary));
        search.setHint("Search chapter");
        search.setBackgroundColor(Color.TRANSPARENT);
        search.setPadding(dp(activity, 8), 0, 0, 0);
        searchRow.addView(search, new LinearLayout.LayoutParams(0, dp(activity, 48), 1));
        content.addView(searchRow, new LinearLayout.LayoutParams(-1, -2));

        ArrayList<SchoolBookChapterEntity> ordered = new ArrayList<>(chapters);
        ordered.sort(ScanChapterDialogs::compareChapters);
        ArrayList<SchoolBookChapterEntity> visible = new ArrayList<>(ordered);
        ListView list = new ListView(activity);
        list.setDivider(null);
        list.setPadding(0, dp(activity, 4), 0, 0);
        list.setClipToPadding(false);
        list.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return visible.size(); }
            @Override public SchoolBookChapterEntity getItem(int position) { return visible.get(position); }
            @Override public long getItemId(int position) { return getItem(position).getChapterRowId(); }
            @Override public boolean hasStableIds() { return true; }
            @Override public View getView(int position, View recycled, android.view.ViewGroup parent) {
                return chapterRow(activity, getItem(position), currentId);
            }
        });
        content.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView empty = text(activity, "No matching chapters", 14, false, R.color.ss_text_secondary);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(0, dp(activity, 18), 0, dp(activity, 18));
        empty.setVisibility(View.GONE);
        content.addView(empty, new LinearLayout.LayoutParams(-1, 0, 1));
        list.setOnItemClickListener((parent, view, position, id) -> {
            SchoolBookChapterEntity selected = (SchoolBookChapterEntity) parent.getItemAtPosition(position);
            dialog.dismiss();
            onSelect.accept(selected);
        });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String query = s.toString().trim().toLowerCase(Locale.ROOT);
                visible.clear();
                for (SchoolBookChapterEntity chapter : ordered) {
                    String value = (chapter.getChapterLabel() + " " + chapter.getDisplayTitle()
                            + " " + chapter.getSecondaryTitle()).toLowerCase(Locale.ROOT);
                    if (value.contains(query)) visible.add(chapter);
                }
                ((BaseAdapter) list.getAdapter()).notifyDataSetChanged();
                list.setVisibility(visible.isEmpty() ? View.GONE : View.VISIBLE);
                empty.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);
                list.setSelection(0);
            }
            @Override public void afterTextChanged(Editable e) {}
        });
        LinearLayout footer = column(activity);
        footer.setPadding(dp(activity, 12), dp(activity, 4), dp(activity, 12), dp(activity, 12));
        footer.addView(action(activity, "Cancel", false, dialog::dismiss), new LinearLayout.LayoutParams(-1, -2));
        root.addView(footer);
        root.setFocusableInTouchMode(true);
        root.requestFocus();
        show(activity, dialog, Math.min(dp(activity, 600), Math.round(activity.getResources().getDisplayMetrics().heightPixels * .84f)));
        Window window = dialog.getWindow();
        if (window != null) window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    }

    public static void confirm(Activity activity, SchoolBookChapterEntity chapter, int count,
            long scannedBytes, Runnable onSave) {
        LinearLayout root = column(activity);
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        scroll.addView(root);
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(scroll);
        header(root, dialog, R.drawable.ic_ask_document, "Add " + count + (count == 1 ? " page" : " pages"), null);
        LinearLayout body = column(activity);
        body.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 12));
        root.addView(body);
        LinearLayout selected = column(activity);
        selected.setPadding(dp(activity, 12), dp(activity, 9), dp(activity, 12), dp(activity, 9));
        selected.setBackground(shape(activity, R.color.ss_blue_soft, 14, 0));
        selected.addView(text(activity, "Selected chapter", 12, false, R.color.ss_text_secondary));
        String fullTitle = chapter.getDisplayTitle();
        String mainTitle = fullTitle;
        String translation = "";
        int translatedAt = fullTitle.lastIndexOf(" (");
        if (translatedAt > 0 && fullTitle.endsWith(")")
                && fullTitle.substring(translatedAt).matches("(?s).*[A-Za-z].*")) {
            mainTitle = fullTitle.substring(0, translatedAt);
            translation = fullTitle.substring(translatedAt + 1);
        }
        selected.addView(text(activity, chapter.getChapterLabel() + " · " + mainTitle,
                16, true, R.color.ss_text_primary));
        if (!translation.isEmpty()) selected.addView(text(activity, translation, 13, false, R.color.ss_text_secondary));
        String secondary = chapter.getSecondaryTitle();
        if (!secondary.isEmpty() && !fullTitle.contains(secondary)) {
            selected.addView(text(activity, secondary, 13, false, R.color.ss_text_secondary));
        }
        body.addView(selected, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout stats = new LinearLayout(activity);
        stats.setGravity(Gravity.CENTER_VERTICAL);
        stats.setPadding(0, dp(activity, 10), 0, dp(activity, 10));
        stats.addView(stat(activity, R.drawable.ic_ask_document, count + (count == 1 ? " new page" : " new pages")),
                new LinearLayout.LayoutParams(0, -2, 1));
        View separator = new View(activity);
        separator.setBackgroundColor(color(activity, R.color.ss_outline));
        stats.addView(separator, new LinearLayout.LayoutParams(dp(activity, 1), dp(activity, 24)));
        stats.addView(stat(activity, R.drawable.ic_study_settings_storage,
                        scannedBytes < 0 ? "Size unavailable" : ScanPageUi.size(scannedBytes) + " scanned"),
                new LinearLayout.LayoutParams(0, -2, 1));
        body.addView(stats, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout notice = new LinearLayout(activity);
        notice.setGravity(Gravity.CENTER_VERTICAL);
        notice.setPadding(dp(activity, 10), dp(activity, 9), dp(activity, 10), dp(activity, 9));
        notice.setBackground(shape(activity, R.color.ss_green_soft, 12, 0));
        notice.addView(icon(activity, R.drawable.ic_cloud_status_shield, R.color.ss_success),
                new LinearLayout.LayoutParams(dp(activity, 22), dp(activity, 22)));
        TextView safe = text(activity, "Existing pages and approvals will remain intact.", 13, false, R.color.ss_success);
        safe.setPadding(dp(activity, 8), 0, 0, 0);
        notice.addView(safe, new LinearLayout.LayoutParams(0, -2, 1));
        body.addView(notice, new LinearLayout.LayoutParams(-1, -2));
        TextView review = text(activity, "New pages will be sent for parent review.", 13, false, R.color.ss_text_secondary);
        review.setPadding(0, dp(activity, 9), 0, dp(activity, 9));
        body.addView(review);

        LinearLayout buttons = new LinearLayout(activity);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        TextView cancel = action(activity, "Cancel", false, dialog::dismiss);
        TextView save = action(activity, "Save for review", true, () -> {
            dialog.dismiss();
            onSave.run();
        });
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, -2, 1);
        left.setMarginEnd(dp(activity, 6));
        buttons.addView(cancel, left);
        buttons.addView(save, new LinearLayout.LayoutParams(0, -2, 1));
        body.addView(buttons);
        show(activity, dialog, -2);
    }

    private static int compareChapters(SchoolBookChapterEntity a, SchoolBookChapterEntity b) {
        BigInteger one = number(a.getChapterNumber()), two = number(b.getChapterNumber());
        if (one != null && two != null) {
            int comparison = one.compareTo(two);
            if (comparison != 0) return comparison;
        } else if (one != null || two != null) return one != null ? -1 : 1;
        int order = Integer.compare(a.getSortOrder(), b.getSortOrder());
        return order != 0 ? order : Long.compare(a.getChapterRowId(), b.getChapterRowId());
    }

    private static BigInteger number(String value) {
        try { return new BigInteger(value.trim()); }
        catch (NumberFormatException ignored) { return null; }
    }

    private static View chapterRow(Activity c, SchoolBookChapterEntity chapter, long currentId) {
        LinearLayout outer = column(c);
        LinearLayout row = new LinearLayout(c);
        boolean current = currentId > 0 && chapter.getChapterRowId() == currentId;
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(c, 48));
        row.setPadding(dp(c, 6), dp(c, 6), dp(c, 6), dp(c, 6));
        row.setBackground(shape(c, current ? R.color.ss_blue_soft : R.color.ss_surface,
                12, current ? R.color.ss_primary : 0));
        String number = chapter.getChapterNumber();
        if (number.isEmpty()) number = String.valueOf(Math.max(1, chapter.getSortOrder()));
        TextView chip = text(c, number, 14, true, R.color.ss_primary_dark);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(c, 5), dp(c, 5), dp(c, 5), dp(c, 5));
        chip.setMinWidth(dp(c, 30));
        chip.setBackground(shape(c, R.color.ss_blue_soft, 8, current ? R.color.ss_blue_border : 0));
        row.addView(chip, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout labels = column(c);
        labels.setPadding(dp(c, 10), 0, dp(c, 6), 0);
        String prefix = chapter.getChapterLabel();
        android.text.SpannableString title = new android.text.SpannableString(prefix + " · " + chapter.getDisplayTitle());
        title.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), 0, prefix.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView titleView = text(c, "", 14, current, R.color.ss_text_primary);
        titleView.setText(title);
        labels.addView(titleView);
        String secondary = chapter.getSecondaryTitle();
        if (!secondary.isEmpty() && !chapter.getDisplayTitle().contains(secondary))
            labels.addView(text(c, secondary, 12, false, R.color.ss_text_secondary));
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        TextView chevron = text(c, "›", 24, false, R.color.ss_primary);
        row.addView(chevron);
        outer.addView(row, new LinearLayout.LayoutParams(-1, -2));
        if (!current) {
            View line = new View(c);
            line.setBackgroundColor(color(c, R.color.ss_divider));
            outer.addView(line, new LinearLayout.LayoutParams(-1, dp(c, 1)));
        }
        return outer;
    }

    private static void header(LinearLayout root, Dialog dialog, int drawable, String title, String subtitle) {
        Context c = root.getContext();
        LinearLayout bar = new LinearLayout(c);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(c, 12), dp(c, 10), dp(c, 8), dp(c, 10));
        bar.setBackgroundColor(color(c, R.color.ss_blue_soft));
        ImageView symbol = icon(c, drawable, R.color.ss_on_primary);
        symbol.setBackground(shape(c, R.color.ss_primary, 10, 0));
        symbol.setPadding(dp(c, 7), dp(c, 7), dp(c, 7), dp(c, 7));
        bar.addView(symbol, new LinearLayout.LayoutParams(dp(c, 38), dp(c, 38)));
        LinearLayout labels = column(c);
        labels.setPadding(dp(c, 10), 0, 0, 0);
        labels.addView(text(c, title, 20, true, R.color.ss_text_primary));
        if (subtitle != null) labels.addView(text(c, subtitle, 12, false, R.color.ss_text_secondary));
        bar.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        TextView close = text(c, "×", 26, false, R.color.ss_primary_dark);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("Close");
        close.setOnClickListener(v -> dialog.dismiss());
        bar.addView(close, new LinearLayout.LayoutParams(dp(c, 44), dp(c, 44)));
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));
    }

    private static LinearLayout stat(Context c, int drawable, String title) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER);
        row.setPadding(dp(c, 4), 0, dp(c, 4), 0);
        row.addView(icon(c, drawable, R.color.ss_primary), new LinearLayout.LayoutParams(dp(c, 20), dp(c, 20)));
        TextView label = text(c, title, 13, true, R.color.ss_text_primary);
        label.setPadding(dp(c, 5), 0, 0, 0);
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        return row;
    }

    private static TextView action(Context c, String title, boolean filled, Runnable click) {
        android.widget.Button b = new android.widget.Button(c);
        b.setText(title);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setTextColor(color(c, filled ? R.color.ss_on_primary : R.color.ss_primary));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setBackgroundTintList(null);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(c, 48));
        b.setPadding(dp(c, 5), dp(c, 8), dp(c, 5), dp(c, 8));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000),
                shape(c, filled ? R.color.ss_primary : R.color.ss_blue_soft, 12, R.color.ss_primary), null));
        b.setOnClickListener(v -> click.run());
        b.setFocusable(true);
        return b;
    }

    private static LinearLayout column(Context c) {
        LinearLayout layout = new LinearLayout(c);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private static TextView text(Context c, String value, int size, boolean bold, int colorId) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color(c, colorId));
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private static ImageView icon(Context c, int resource, int tint) {
        ImageView v = new ImageView(c);
        v.setImageResource(resource);
        v.setColorFilter(color(c, tint));
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return v;
    }

    private static GradientDrawable shape(Context c, int fill, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color(c, fill));
        d.setCornerRadius(dp(c, radius));
        if (stroke != 0) d.setStroke(dp(c, 1), color(c, stroke));
        return d;
    }

    private static void show(Activity a, Dialog dialog, int height) {
        dialog.show();
        Window w = dialog.getWindow();
        if (w == null) return;
        w.setBackgroundDrawable(shape(a, R.color.ss_surface, 22, 0));
        w.getDecorView().setClipToOutline(true);
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        w.setDimAmount(.46f);
        w.setLayout(Math.min(a.getResources().getDisplayMetrics().widthPixels - dp(a, 32), dp(a, 440)), height);
    }

    private static int color(Context c, int id) { return ContextCompat.getColor(c, id); }
    private static int dp(Context c, int v) { return ScanPageUi.dp(c, v); }
}
