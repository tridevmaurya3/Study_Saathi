package com.tridev.studysaathi.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.ImageButton;
import android.util.TypedValue;
import androidx.core.content.ContextCompat;
import com.tridev.studysaathi.R;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Shared local scan preview. Sharing requires an explicit user action. */
public final class ScanPageUi {
    private ScanPageUi() {}
    public static Uri uri(String path) {
        if (path == null || path.trim().isEmpty()) return null;
        return path.startsWith("/") ? Uri.fromFile(new File(path)) : Uri.parse(path);
    }
    public static long bytes(Context context, Uri uri) {
        if (uri == null) return -1L;
        try {
            if ("file".equals(uri.getScheme())) {
                File file = new File(uri.getPath());
                return file.isFile() ? file.length() : -1L;
            }
            if ("content".equals(uri.getScheme())) {
                try (Cursor cursor = context.getContentResolver().query(uri,
                        new String[]{OpenableColumns.SIZE}, null, null, null)) {
                    if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) return cursor.getLong(0);
                }
            }
        } catch (Exception ignored) {}
        return -1L;
    }
    public static String size(long bytes) {
        if (bytes < 0) return "Unavailable";
        if (bytes >= 1024L * 1024L) return String.format(Locale.US, "%.2f MB", bytes / 1048576.0);
        if (bytes == 0) return "0 KB";
        return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
    }
    public static String size(Context context, Uri uri) { return size(bytes(context, uri)); }

    public static void attach(Activity activity, ImageView image, Uri uri) {
        attach(activity, image, uri == null ? Collections.emptyList() : Collections.singletonList(uri), 0);
    }
    public static void attach(Activity activity, ImageView image, List<Uri> uris, int index) {
        attach(activity, image, uris, index, 0, false);
    }
    public static void attach(Activity activity, ImageView image, List<Uri> uris, int index, long chapterId, boolean approvedOnly) {
        Uri selected = index >= 0 && index < uris.size() ? uris.get(index) : null;
        View child = image;
        ViewGroup parent = image.getParent() instanceof ViewGroup ? (ViewGroup) image.getParent() : null;
        while (parent != null && (!(parent instanceof LinearLayout)
                || ((LinearLayout) parent).getOrientation() != LinearLayout.VERTICAL)) {
            child = parent;
            parent = parent.getParent() instanceof ViewGroup ? (ViewGroup) parent.getParent() : null;
        }
        if (parent != null) {
            String tag = "scan_size_" + image.getId();
            TextView label = parent.findViewWithTag(tag);
            if (label == null) {
                label = new TextView(activity);
                label.setTag(tag);
                label.setTextSize(12);
                label.setGravity(android.view.Gravity.CENTER);
                label.setPadding(0, 4, 0, 5);
                parent.addView(label, parent.indexOfChild(child) + 1,
                        new LinearLayout.LayoutParams(-1, -2));
            }
            label.setText("Scanned: " + size(activity, selected) + "  ·  Open full screen");
            label.setVisibility(selected == null || image.getVisibility() != View.VISIBLE ? View.GONE : View.VISIBLE);
            List<Uri> copy = new ArrayList<>(uris);
            label.setOnClickListener(v -> show(activity, copy, index, chapterId, approvedOnly));
        }
        List<Uri> copy = new ArrayList<>(uris);
        image.setOnClickListener(selected == null ? null : v -> show(activity, copy, index, chapterId, approvedOnly));
        image.setClickable(selected != null);
    }
    public static void show(Activity activity, Uri uri) {
        if (uri != null) show(activity, Collections.singletonList(uri), 0);
    }
    public static void show(Activity activity, List<Uri> uris, int initialIndex) {
        show(activity, uris, initialIndex, 0, false);
    }
    public static void show(Activity activity, List<Uri> uris, int initialIndex, long chapterId, boolean approvedOnly) {
        if (uris.isEmpty() || initialIndex < 0 || initialIndex >= uris.size() || activity.isFinishing()) return;
        Dialog dialog = new Dialog(activity, R.style.Theme_StudySaathi);
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setBackgroundColor(ContextCompat.getColor(activity, R.color.ss_background));
        TextView header = new TextView(activity);
        header.setTextColor(ContextCompat.getColor(activity, R.color.ss_text_primary));
        header.setPadding(dp(activity, 16), dp(activity, 12), dp(activity, 8), dp(activity, 12));
        header.setTextSize(14);
        header.setSingleLine(true);
        header.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(android.view.Gravity.CENTER);
        actions.setPadding(dp(activity, 6), dp(activity, 5), dp(activity, 6), dp(activity, 5));
        actions.setBackgroundColor(ContextCompat.getColor(activity, R.color.ss_surface));
        ImageView image = new ImageView(activity);
        image.setScaleType(ImageView.ScaleType.MATRIX);
        image.setContentDescription("Original scanned page");
        LinearLayout top = new LinearLayout(activity);
        top.setGravity(android.view.Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(ContextCompat.getColor(activity, R.color.ss_surface));
        top.addView(header, new LinearLayout.LayoutParams(0, -2, 1));
        ImageButton share = new ImageButton(activity);
        share.setImageResource(R.drawable.ic_ask_share);
        share.setColorFilter(ContextCompat.getColor(activity, R.color.ss_primary));
        share.setContentDescription("Share scanned content");
        TypedValue ripple = new TypedValue();
        activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true);
        share.setBackground(rounded(activity, true));
        share.setPadding(dp(activity, 12), dp(activity, 12), dp(activity, 12), dp(activity, 12));
        LinearLayout.LayoutParams shareParams = new LinearLayout.LayoutParams(dp(activity, 44), dp(activity, 44));
        shareParams.setMarginEnd(dp(activity, 5));
        top.addView(share, shareParams);
        layout.addView(top, new LinearLayout.LayoutParams(-1, -2));
        layout.addView(image, new LinearLayout.LayoutParams(-1, 0, 1));
        layout.addView(actions, new LinearLayout.LayoutParams(-1, -2));
        int[] index = {initialIndex};
        share.setOnClickListener(v -> ScanShareUi.show(activity, new ArrayList<>(uris), index[0], chapterId, approvedOnly));
        Bitmap[] bitmap = {null};
        Matrix matrix = new Matrix();
        float[] fit = {1f}, zoom = {1f};
        Runnable reset = () -> {
            Bitmap b = bitmap[0];
            if (b == null || image.getWidth() <= 0 || image.getHeight() <= 0) return;
            fit[0] = Math.min((float) image.getWidth()/b.getWidth(), (float) image.getHeight()/b.getHeight());
            zoom[0] = 1f;
            matrix.reset();
            matrix.setScale(fit[0], fit[0]);
            matrix.postTranslate((image.getWidth()-b.getWidth()*fit[0])/2f,
                    (image.getHeight()-b.getHeight()*fit[0])/2f);
            image.setImageMatrix(matrix);
        };
        Runnable load = () -> {
            Uri uri = uris.get(index[0]);
            Bitmap previous = bitmap[0];
            bitmap[0] = decode(activity, uri);
            image.setImageBitmap(bitmap[0]);
            if (previous != null) previous.recycle();
            header.setText("Page " + (index[0]+1) + " of " + uris.size());
            if (bitmap[0] == null) Toast.makeText(activity, "Original scan unavailable", Toast.LENGTH_SHORT).show();
            image.post(reset);
        };
        java.util.function.Consumer<Float> scale = factor -> {
            float next = Math.max(1f, Math.min(5f, zoom[0]*factor));
            if (next == 1f) { reset.run(); return; }
            matrix.postScale(next/zoom[0], next/zoom[0], image.getWidth()/2f, image.getHeight()/2f);
            zoom[0] = next;
            image.setImageMatrix(matrix);
        };
        ScaleGestureDetector pinch = new ScaleGestureDetector(activity, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector detector) { scale.accept(detector.getScaleFactor()); return true; }
        });
        GestureDetector gestures = new GestureDetector(activity, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onDoubleTap(MotionEvent e) { if (zoom[0] > 1f) reset.run(); else scale.accept(2f); return true; }
            @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                if (zoom[0] > 1f && !pinch.isInProgress()) { matrix.postTranslate(-dx,-dy); image.setImageMatrix(matrix); }
                return true;
            }
            @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                if (zoom[0] <= 1f && a != null && b != null && Math.abs(b.getX()-a.getX()) > 80 && Math.abs(vx)>Math.abs(vy)) {
                    int next = index[0]+(vx < 0 ? 1 : -1);
                    if (next >= 0 && next < uris.size()) { index[0]=next; load.run(); }
                }
                return true;
            }
        });
        image.setOnTouchListener((v,event) -> { pinch.onTouchEvent(event); gestures.onTouchEvent(event); return true; });
        addAction(actions, "‹", () -> { if (index[0]>0) { index[0]--; load.run(); } });
        addAction(actions, "−", () -> scale.accept(.8f));
        addAction(actions, "Fit", reset);
        addAction(actions, "+", () -> scale.accept(1.25f));
        addAction(actions, "›", () -> { if (index[0]+1<uris.size()) { index[0]++; load.run(); } });
        addAction(actions, "Close", dialog::dismiss);
        dialog.setContentView(layout);
        dialog.setOnDismissListener(d -> { image.setImageDrawable(null); if (bitmap[0]!=null) bitmap[0].recycle(); });
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN
                    | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
            window.setBackgroundDrawableResource(android.R.color.transparent);
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false);
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(layout, (v, insets) -> {
                androidx.core.graphics.Insets safe = insets.getInsets(
                        androidx.core.view.WindowInsetsCompat.Type.systemBars()
                                | androidx.core.view.WindowInsetsCompat.Type.displayCutout());
                v.setPadding(safe.left, safe.top, safe.right, safe.bottom);
                return insets;
            });
            window.setLayout(-1,-1);
            androidx.core.view.ViewCompat.requestApplyInsets(layout);
        }
        image.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (r-l != or-ol || b-t != ob-ot) reset.run();
        });
        load.run();
    }
    private static void addAction(LinearLayout container, String title, Runnable action) {
        TextView button = new TextView(container.getContext());
        button.setText(title); button.setTextColor(ContextCompat.getColor(container.getContext(), R.color.ss_primary)); button.setTextSize(14);
        button.setGravity(android.view.Gravity.CENTER); button.setSingleLine(true);
        button.setBackground(rounded(container.getContext(), "Fit".equals(title)));
        button.setContentDescription("‹".equals(title) ? "Previous page" : "›".equals(title) ? "Next page" : "−".equals(title) ? "Zoom out" : "+".equals(title) ? "Zoom in" : title);
        button.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0,dp(container.getContext(), 44), "Close".equals(title) ? 1.6f : 1f);
        params.setMargins(dp(container.getContext(), 2), 0, dp(container.getContext(), 2), 0);
        container.addView(button, params);
    }
    static android.graphics.drawable.GradientDrawable rounded(Context context, boolean selected) {
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(ContextCompat.getColor(context, selected ? R.color.ss_surface_muted : R.color.ss_surface));
        bg.setCornerRadius(dp(context, 18));
        bg.setStroke(dp(context, 1), ContextCompat.getColor(context, R.color.ss_outline));
        return bg;
    }
    public static int dp(Context context, int value) {
        return (int) (context.getResources().getDisplayMetrics().density * value + .5f);
    }
    private static Bitmap decode(Context context, Uri uri) {
        if (uri == null) return null;
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            try (InputStream stream = context.getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(stream,null,options); }
            if (options.outWidth <= 0 || options.outHeight <= 0) return null;
            options.inSampleSize = 1;
            while (Math.max(options.outWidth,options.outHeight)/options.inSampleSize > 4096) options.inSampleSize *= 2;
            options.inJustDecodeBounds = false;
            try (InputStream stream = context.getContentResolver().openInputStream(uri)) { return BitmapFactory.decodeStream(stream,null,options); }
        } catch (Exception | OutOfMemoryError ignored) { return null; }
    }
}
