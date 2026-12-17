package com.tridev.studysaathi.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.tridev.studysaathi.R;
import com.tridev.studysaathi.data.content.storage.DigitalChapterFiles;
import com.tridev.studysaathi.data.content.storage.ScanShareFiles;
import com.tridev.studysaathi.data.local.database.StudySaathiDatabase;
import com.tridev.studysaathi.data.local.entity.SchoolBookEntity;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterEntity;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterPageEntity;
import java.io.File;
import java.io.IOException;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Parent chapter-list exports. Source pages are read-only; shares use isolated FileProvider cache files. */
public final class ChapterScanExportUi {
    private ChapterScanExportUi() {}

    public static void showChapterMenu(View anchor, Runnable view, Runnable edit, Runnable share, Runnable remove) {
        Context c = anchor.getContext();
        LinearLayout panel = column(c);
        panel.setPadding(dp(c, 5), dp(c, 4), dp(c, 5), dp(c, 4));
        PopupWindow popup = new PopupWindow(panel, ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popup.setBackgroundDrawable(shape(c, R.color.ss_surface, 14, R.color.ss_blue_border));
        popup.setElevation(dp(c, 6));
        popup.setOutsideTouchable(true);
        String[] titles = {"View Chapter", "Edit Chapter", "Share as…", "Remove Chapter"};
        Runnable[] actions = {view, edit, share, remove};
        for (int i = 0; i < titles.length; i++) {
            final int index = i;
            TextView row = ScanDialogs.label(c, titles[i], 14, i == 2);
            row.setSingleLine(true);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinHeight(dp(c, 40));
            row.setPadding(dp(c, 12), dp(c, 6), dp(c, 12), dp(c, 6));
            if (i == 2) {
                row.setTextColor(color(c, R.color.ss_primary));
                row.setBackground(shape(c, R.color.ss_blue_soft, 8, 0));
            } else if (i == 3) row.setTextColor(color(c, R.color.ss_error));
            panel.addView(row, new LinearLayout.LayoutParams(-1, -2));
            row.setFocusable(true);
            row.setOnClickListener(v -> { popup.dismiss(); actions[index].run(); });
            if (i < titles.length - 1) {
                View line = new View(c);
                line.setBackgroundColor(color(c, R.color.ss_divider));
                panel.addView(line, new LinearLayout.LayoutParams(-1, dp(c, 1)));
            }
        }
        panel.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        // Anchor on the right of the three-dot button; the framework adjusts vertically if needed.
        popup.setWidth(Math.min(panel.getMeasuredWidth(), c.getResources().getDisplayMetrics().widthPixels - dp(c, 24)));
        popup.showAsDropDown(anchor, 0, dp(c, 2), Gravity.END);
    }

    public static void showChapterShare(Activity activity, long bookId, SchoolBookChapterEntity chapter) {
        if (!alive(activity)) return;
        LinearLayout body = ScanDialogs.body(activity);
        AlertDialog dialog = ScanDialogs.create(activity, body);
        LinearLayout heading = new LinearLayout(activity);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setPadding(dp(activity, 10), dp(activity, 8), dp(activity, 6), dp(activity, 8));
        heading.setBackground(shape(activity, R.color.ss_blue_soft, 14, 0));
        LinearLayout labels = column(activity);
        ScanDialogs.heading(labels, "Share Chapter", chapter.getChapterLabel() + " · " + chapter.getDisplayTitle());
        heading.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        TextView close = ScanDialogs.label(activity, "×", 25, true);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("Close");
        close.setOnClickListener(v -> dialog.dismiss());
        heading.addView(close, new LinearLayout.LayoutParams(dp(activity, 44), dp(activity, 44)));
        body.addView(heading, new LinearLayout.LayoutParams(-1, -2));
        shareChoice(body, R.drawable.ic_ask_document, "Share as PDF", "All scanned pages in one PDF", () -> {
            dialog.dismiss();
            prepare(activity, bookId, chapter.getChapterRowId(), chapter.getDisplayTitle(), false, false);
        });
        shareChoice(body, android.R.drawable.ic_menu_gallery, "Share as Image", "Share scanned pages as images", () -> {
            dialog.dismiss();
            prepare(activity, bookId, chapter.getChapterRowId(), chapter.getDisplayTitle(), true, false);
        });
        com.google.android.material.button.MaterialButton cancel = ScanDialogs.button(activity, "Cancel", false);
        cancel.setOnClickListener(v -> dialog.dismiss());
        body.addView(cancel, new LinearLayout.LayoutParams(-1, -2));
        ScanDialogs.show(dialog, activity);
    }

    private static void shareChoice(LinearLayout body, int iconId, String title, String subtitle, Runnable action) {
        Context c = body.getContext();
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(c, 10), dp(c, 10), dp(c, 10), dp(c, 10));
        row.setBackground(shape(c, R.color.ss_blue_soft, 12, 0));
        row.addView(icon(c, iconId), new LinearLayout.LayoutParams(dp(c, 30), dp(c, 30)));
        LinearLayout labels = column(c);
        labels.setPadding(dp(c, 10), 0, dp(c, 6), 0);
        labels.addView(ScanDialogs.label(c, title, 16, true));
        TextView description = ScanDialogs.label(c, subtitle, 12, false);
        description.setTextColor(color(c, R.color.ss_text_secondary));
        labels.addView(description);
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        TextView arrow = ScanDialogs.label(c, "›", 23, true);
        arrow.setTextColor(color(c, R.color.ss_primary));
        row.addView(arrow);
        row.setFocusable(true);
        row.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(c, 8);
        body.addView(row, params);
    }

    public static void exportSubject(Activity activity, long bookId, String subjectTitle, boolean preview) {
        prepare(activity, bookId, 0L, subjectTitle, false, preview);
    }

    private static final class Selection {
        final List<Uri> scans = new ArrayList<>();
        final List<String> chapters = new ArrayList<>();
        String title;
    }

    private static Selection collect(Context context, long bookId, long chapterId, String title) throws IOException {
        StudySaathiDatabase db = StudySaathiDatabase.getInstance(context);
        SchoolBookEntity current = db.schoolBookDao().getBookByRowId(bookId);
        if (current == null) throw new IOException("Book is no longer available.");
        Selection result = new Selection();
        result.title = title == null || title.trim().isEmpty() ? "Subject" : title;
        if (chapterId > 0) {
            SchoolBookChapterEntity chapter = db.schoolBookChapterDao().getChapterByRowId(chapterId);
            if (chapter == null || chapter.getBookRowId() != bookId)
                throw new IOException("Chapter is no longer available.");
            addScans(db, result, chapter);
        } else {
            // Subject scope spans all books belonging to the very same subject row (not search results).
            if (current.getSubjectRowId() <= 0) throw new IOException("Subject is no longer available.");
            com.tridev.studysaathi.data.local.entity.SchoolSubjectEntity subject =
                    db.schoolSubjectDao().getSubjectByRowId(current.getSubjectRowId());
            if (subject != null) {
                String name = subject.getDisplayName(false);
                if (name.isEmpty()) name = subject.getDisplayName(true);
                if (!name.isEmpty()) result.title = name;
            }
            for (SchoolBookEntity book : db.schoolBookDao().getBooksForSubject(current.getSubjectRowId())) {
                List<SchoolBookChapterEntity> chapters = new ArrayList<>(
                        db.schoolBookChapterDao().getChaptersForBook(book.getBookRowId()));
                chapters.sort(ChapterScanExportUi::compareChapters);
                for (SchoolBookChapterEntity chapter : chapters) addScans(db, result, chapter);
            }
        }
        if (result.scans.isEmpty()) throw new IOException("No scanned pages are available.");
        return result;
    }

    static int compareChapters(SchoolBookChapterEntity a, SchoolBookChapterEntity b) {
        BigInteger x = number(a.getChapterNumber()), y = number(b.getChapterNumber());
        if (x != null && y != null) {
            int compare = x.compareTo(y);
            if (compare != 0) return compare;
        } else if (x != null || y != null) return x != null ? -1 : 1;
        int order = Integer.compare(a.getSortOrder(), b.getSortOrder());
        return order != 0 ? order : Long.compare(a.getChapterRowId(), b.getChapterRowId());
    }

    private static BigInteger number(String value) {
        try { return new BigInteger(value.trim()); }
        catch (NumberFormatException e) { return null; }
    }

    private static void addScans(StudySaathiDatabase db, Selection selection, SchoolBookChapterEntity chapter) {
        // DAO orders by page_order ASC. Digital-only pages do not have a scan.
        for (SchoolBookChapterPageEntity page : db.schoolBookChapterPageDao().getPagesForChapter(chapter.getChapterRowId())) {
            Uri uri = ScanPageUi.uri(page.getPersistentPageImagePath());
            if (uri == null) continue;
            selection.scans.add(uri);
            selection.chapters.add(chapter.getChapterLabel() + " · " + chapter.getDisplayTitle());
        }
    }

    private static void prepare(Activity activity, long bookId, long chapterId, String title, boolean images, boolean preview) {
        if (!alive(activity)) return;
        LinearLayout body = ScanDialogs.body(activity);
        ScanDialogs.heading(body, preview ? "Preparing PDF preview" : "Preparing share", "Creating files on this device…");
        ProgressBar bar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(true);
        body.addView(bar, new LinearLayout.LayoutParams(-1, dp(activity, 20)));
        AlertDialog progress = ScanDialogs.create(activity, body);
        progress.setCancelable(false);
        ScanDialogs.show(progress, activity);
        Context context = activity.getApplicationContext();
        DigitalChapterFiles.EXECUTOR.execute(() -> {
            File folder = null;
            try {
                Selection selection = collect(context, bookId, chapterId, title);
                folder = ScanShareFiles.newFolder(context);
                List<File> files = images ? ScanShareFiles.images(context, folder, selection.scans)
                        : Collections.singletonList(ScanShareFiles.scanPdf(context, folder, selection.scans));
                if (!images) {
                    String safeName = selection.title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
                    if (safeName.length() > 80) safeName = safeName.substring(0, 80);
                    if (safeName.isEmpty()) safeName = "Study-Saathi";
                    File named = new File(folder, safeName + (chapterId > 0 ? "-Chapter.pdf" : "-Subject.pdf"));
                    if (files.get(0).renameTo(named)) files = Collections.singletonList(named);
                }
                File exported = folder;
                List<File> ready = files;
                activity.runOnUiThread(() -> {
                    if (!alive(activity)) { ScanShareFiles.remove(exported); return; }
                    progress.dismiss();
                    if (preview) {
                        try { showPreview(activity, ready.get(0), selection); }
                        catch (Exception e) {
                            ScanShareFiles.remove(exported);
                            message(activity, "Could not open the generated PDF.");
                        }
                    } else shareFiles(activity, ready, images);
                });
            } catch (Exception | OutOfMemoryError e) {
                if (folder != null) ScanShareFiles.remove(folder);
                activity.runOnUiThread(() -> {
                    if (!alive(activity)) return;
                    progress.dismiss();
                    message(activity, e.getMessage() == null ? "Could not create the files." : e.getMessage());
                });
            }
        });
    }

    private static void shareFiles(Activity activity, List<File> files, boolean images) {
        try {
            ArrayList<Uri> attachments = new ArrayList<>();
            for (File file : files) attachments.add(FileProvider.getUriForFile(activity,
                    activity.getPackageName() + ".fileprovider", file));
            String mime = images ? "image/*" : "application/pdf";
            if (images && attachments.size() == 1) {
                String actual = activity.getContentResolver().getType(attachments.get(0));
                if (actual != null && actual.startsWith("image/")) mime = actual;
            }
            Intent send = ScanShareUi.createSendIntent(activity, attachments, mime);
            activity.startActivity(Intent.createChooser(send, "Share with"));
        } catch (RuntimeException e) {
            message(activity, "No compatible sharing app available.");
        }
    }

    /** Render the exact generated PDF, with bounded visible-page bitmaps and one render worker. */
    private static void showPreview(Activity activity, File pdf, Selection selection) throws IOException {
        ParcelFileDescriptor fd = ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY);
        PdfRenderer renderer;
        try { renderer = new PdfRenderer(fd); }
        catch (IOException | RuntimeException e) { fd.close(); throw e; }
        if (renderer.getPageCount() != selection.chapters.size()) {
            renderer.close();
            throw new IOException("PDF page count does not match the scans.");
        }
        Dialog dialog = new Dialog(activity, R.style.Theme_StudySaathi);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = column(activity);
        root.setBackgroundColor(color(activity, R.color.ss_surface));
        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(activity, 6), dp(activity, 5), dp(activity, 6), dp(activity, 5));
        header.setBackground(shape(activity, R.color.ss_surface, 16, R.color.ss_outline));
        TextView back = ScanDialogs.label(activity, "‹", 27, true);
        back.setGravity(Gravity.CENTER);
        back.setTextColor(color(activity, R.color.ss_primary));
        back.setContentDescription("Back");
        back.setOnClickListener(v -> dialog.dismiss());
        header.addView(back, new LinearLayout.LayoutParams(dp(activity, 44), dp(activity, 48)));
        LinearLayout labels = column(activity);
        ScanDialogs.heading(labels, "Subject PDF Preview", selection.title + " · All scanned chapters");
        header.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView share = icon(activity, R.drawable.ic_ask_share);
        share.setPadding(dp(activity, 10), dp(activity, 10), dp(activity, 10), dp(activity, 10));
        share.setBackground(shape(activity, R.color.ss_blue_soft, 12, 0));
        share.setContentDescription("Share PDF");
        share.setOnClickListener(v -> shareFiles(activity, Collections.singletonList(pdf), false));
        header.addView(share, new LinearLayout.LayoutParams(dp(activity, 44), dp(activity, 44)));
        root.addView(header, new LinearLayout.LayoutParams(-1, -2));

        RecyclerView list = new RecyclerView(activity);
        list.setLayoutManager(new LinearLayoutManager(activity));
        list.setPadding(dp(activity, 8), dp(activity, 6), dp(activity, 8), dp(activity, 6));
        list.setClipToPadding(false);
        PdfPages adapter = new PdfPages(activity, renderer, selection.chapters);
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout footer = new LinearLayout(activity);
        footer.setPadding(dp(activity, 8), dp(activity, 3), dp(activity, 8), dp(activity, 3));
        com.google.android.material.button.MaterialButton close = ScanDialogs.button(activity, "Close", false);
        close.setOnClickListener(v -> dialog.dismiss());
        com.google.android.material.button.MaterialButton send = ScanDialogs.button(activity, "Share PDF", true);
        send.setOnClickListener(v -> shareFiles(activity, Collections.singletonList(pdf), false));
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, -2, 1);
        left.setMarginEnd(dp(activity, 6));
        footer.addView(close, left);
        footer.addView(send, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(footer, new LinearLayout.LayoutParams(-1, -2));
        dialog.setContentView(root);
        dialog.setOnDismissListener(d -> { list.setAdapter(null); adapter.close(); });
        try {
            dialog.show();
            Window window = dialog.getWindow();
            if (window != null) {
                window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN
                        | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
                window.setBackgroundDrawableResource(android.R.color.transparent);
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false);
                androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
                    androidx.core.graphics.Insets safe = insets.getInsets(
                            androidx.core.view.WindowInsetsCompat.Type.systemBars()
                                    | androidx.core.view.WindowInsetsCompat.Type.displayCutout());
                    v.setPadding(safe.left, safe.top, safe.right, safe.bottom);
                    return insets;
                });
                window.setLayout(-1, -1);
                androidx.core.view.ViewCompat.requestApplyInsets(root);
            }
        } catch (RuntimeException e) { adapter.close(); throw e; }
    }

    private static final class PdfPages extends RecyclerView.Adapter<PdfPages.Holder> {
        final Activity activity;
        final PdfRenderer renderer;
        final List<String> chapters;
        final ExecutorService worker = Executors.newSingleThreadExecutor();
        final int width;
        volatile boolean closed;

        PdfPages(Activity activity, PdfRenderer renderer, List<String> chapters) {
            this.activity = activity; this.renderer = renderer; this.chapters = chapters;
            width = Math.max(1, Math.min(1400, activity.getResources().getDisplayMetrics().widthPixels - dp(activity, 16)));
        }
        static final class Holder extends RecyclerView.ViewHolder {
            final TextView heading, status;
            final ImageView image;
            Bitmap bitmap;
            volatile int generation;
            Holder(LinearLayout row, TextView heading, ImageView image, TextView status) {
                super(row); this.heading = heading; this.image = image; this.status = status;
            }
            void clear() {
                generation++;
                image.setImageDrawable(null);
                // The previous bitmap may still be referenced by a hardware display list.
                bitmap = null;
            }
        }
        @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout row = column(activity);
            row.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            TextView heading = ScanDialogs.label(activity, "", 14, true);
            heading.setTextColor(color(activity, R.color.ss_primary));
            heading.setPadding(dp(activity, 8), dp(activity, 6), dp(activity, 8), dp(activity, 6));
            heading.setBackground(shape(activity, R.color.ss_blue_soft, 10, 0));
            row.addView(heading, new LinearLayout.LayoutParams(-1, -2));
            ImageView image = new ImageView(activity);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setBackgroundColor(Color.WHITE);
            row.addView(image, new LinearLayout.LayoutParams(-1, Math.round((activity.getResources().getDisplayMetrics().widthPixels - dp(activity, 16)) * 842f / 595f)));
            TextView status = ScanDialogs.label(activity, "", 12, false);
            row.addView(status);
            row.setPadding(0, 0, 0, dp(activity, 8));
            return new Holder(row, heading, image, status);
        }
        @Override public int getItemCount() { return chapters.size(); }
        @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
            holder.clear();
            holder.heading.setText(chapters.get(position) + "  ·  Page " + (position + 1) + "/" + chapters.size());
            holder.status.setText("Loading page…");
            final int generation = holder.generation;
            if (closed) return;
            worker.execute(() -> {
                if (closed || generation != holder.generation) return;
                Bitmap bitmap = null;
                try (PdfRenderer.Page page = renderer.openPage(position)) {
                    int height = Math.max(1, Math.round(width * (float) page.getHeight() / page.getWidth()));
                    bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                    bitmap.eraseColor(Color.WHITE);
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                } catch (Exception | OutOfMemoryError e) {
                    if (bitmap != null) bitmap.recycle();
                    activity.runOnUiThread(() -> {
                        if (!closed && generation == holder.generation) holder.status.setText("Could not render page.");
                    });
                    return;
                }
                final Bitmap rendered = bitmap;
                activity.runOnUiThread(() -> {
                    if (closed || generation != holder.generation) { rendered.recycle(); return; }
                    holder.bitmap = rendered;
                    holder.image.setImageBitmap(rendered);
                    holder.status.setText("");
                });
            });
        }
        @Override public void onViewRecycled(@NonNull Holder holder) { holder.clear(); super.onViewRecycled(holder); }
        void close() {
            if (closed) return;
            closed = true;
            worker.execute(renderer::close);
            worker.shutdown();
        }
    }

    private static LinearLayout column(Context c) {
        LinearLayout layout = new LinearLayout(c); layout.setOrientation(LinearLayout.VERTICAL); return layout;
    }
    private static ImageView icon(Context c, int resource) {
        ImageView v = new ImageView(c); v.setImageResource(resource); v.setColorFilter(color(c, R.color.ss_primary)); return v;
    }
    private static GradientDrawable shape(Context c, int fill, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color(c, fill)); d.setCornerRadius(dp(c, radius));
        if (stroke != 0) d.setStroke(dp(c, 1), color(c, stroke)); return d;
    }
    private static int color(Context c, int id) { return ContextCompat.getColor(c, id); }
    private static int dp(Context c, int n) { return ScanPageUi.dp(c, n); }
    private static boolean alive(Activity a) { return !a.isFinishing() && !a.isDestroyed(); }
    private static void message(Activity a, String value) { if (alive(a)) Toast.makeText(a, value, Toast.LENGTH_LONG).show(); }
}
