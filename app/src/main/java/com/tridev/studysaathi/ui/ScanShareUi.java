package com.tridev.studysaathi.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tridev.studysaathi.data.content.storage.DigitalChapterFiles;
import com.tridev.studysaathi.data.content.storage.ScanShareFiles;
import com.tridev.studysaathi.data.local.database.StudySaathiDatabase;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterEntity;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterPageEntity;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterContentEntity;
import com.tridev.studysaathi.data.local.entity.SchoolBookEntity;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Material-themed sharing flow. Scope is explicit; student readers export only approved content. */
public final class ScanShareUi {
    private ScanShareUi() {}

    public static void show(Activity activity, List<Uri> previews, int selected,
                            long chapterId, boolean approvedOnly) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        List<String> scopes = new ArrayList<>();
        scopes.add("Current page");
        if (chapterId > 0) {
            scopes.add("Complete chapter");
            scopes.add("Complete subject");
        } else if (previews.size() > 1) scopes.add("All scanned pages");
        new MaterialAlertDialogBuilder(activity)
                .setTitle("Share content")
                .setItems(scopes.toArray(new String[0]), (dialog, scope) -> {
                    List<String> formats = new ArrayList<>();
                    formats.add(scope == 0 ? "Share as image" : "Share as images");
                    formats.add("Share scanned PDF");
                    if (chapterId > 0) formats.add("Share digital content as PDF");
                    new MaterialAlertDialogBuilder(activity).setTitle(scopes.get(scope))
                            .setItems(formats.toArray(new String[0]), (d, format) ->
                                    export(activity, new ArrayList<>(previews), selected, chapterId, approvedOnly, scope, format))
                            .setNegativeButton(android.R.string.cancel, null).show();
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private static List<SchoolBookChapterPageEntity> pages(StudySaathiDatabase db, long id, boolean approved) {
        return approved ? db.schoolBookChapterPageDao().getApprovedPagesForChapter(id)
                : db.schoolBookChapterPageDao().getPagesForChapter(id);
    }

    private static void addChapter(StudySaathiDatabase db, SchoolBookChapterEntity chapter, boolean approved,
                                   List<Uri> scans, List<ScanShareFiles.DigitalSection> text) {
        String title = chapter.getDisplayTitle();
        List<SchoolBookChapterPageEntity> pages = pages(db, chapter.getChapterRowId(), approved);
        for (SchoolBookChapterPageEntity page : pages) {
            scans.add(ScanPageUi.uri(page.getPersistentPageImagePath()));
            addDigitalPage(text, title, page);
        }
        // The chapter summary is parent-maintained; avoid exporting unreviewed chapter-wide
        // content from the student reader, where only individually approved pages are visible.
        if (!approved) {
            SchoolBookChapterContentEntity content = db.schoolBookChapterContentDao().getContentForChapter(chapter.getChapterRowId());
            if (content != null) {
                String matter = join(content.getChapterIntroductionEnglish(), content.getChapterIntroductionHindi(),
                        content.getDetailedExplanationEnglish(), content.getDetailedExplanationHindi(),
                        content.getKeyPointsEnglish(), content.getKeyPointsHindi(),
                        content.getImportantTermsEnglish(), content.getImportantTermsHindi(),
                        content.getWorkedExamplesEnglish(), content.getWorkedExamplesHindi(),
                        content.getRealLifeExamplesEnglish(), content.getRealLifeExamplesHindi(),
                        content.getCommonMistakesEnglish(), content.getCommonMistakesHindi(),
                        content.getChapterSummaryEnglish(), content.getChapterSummaryHindi(),
                        content.getPracticeQuestionsJson(), content.getSourcePageReferencesJson());
                if (!matter.isEmpty()) text.add(new ScanShareFiles.DigitalSection(title + "\n\n" + matter, null));
            }
        }
    }

    private static String join(String... parts) {
        StringBuilder text = new StringBuilder();
        for (String part : parts) if (part != null && !part.trim().isEmpty()
                && !"[]".equals(part.trim()) && !"{}".equals(part.trim())) {
            if (text.length() > 0) text.append("\n\n");
            text.append(part.trim());
        }
        return text.toString();
    }

    private static void addDigitalPage(List<ScanShareFiles.DigitalSection> text, String title, SchoolBookChapterPageEntity page) {
        String matter = join(page.getRawOcrText(), page.getIntroductionEnglish(), page.getIntroductionHindi(),
                page.getExplanationEnglish(), page.getExplanationHindi(), page.getKeyPointsEnglish(),
                page.getKeyPointsHindi(), page.getExamplesEnglish(), page.getExamplesHindi(),
                page.getSummaryEnglish(), page.getSummaryHindi(), page.getExercisesJson());
        File diagram = new File(page.getPersistentPageImagePath() + ".diagram.jpg");
        Uri figure = diagram.isFile() ? Uri.fromFile(diagram) : null;
        if (!matter.isEmpty() || figure != null)
            text.add(new ScanShareFiles.DigitalSection(join(title, page.getPageTitle(), matter), figure));
    }

    private static void export(Activity activity, List<Uri> previews, int selected,
                               long chapterId, boolean approved, int scope, int format) {
        AlertDialog progress = new MaterialAlertDialogBuilder(activity)
                .setTitle("Preparing share")
                .setMessage("Creating files on this device…")
                .setCancelable(false).show();
        android.content.Context context = activity.getApplicationContext();
        DigitalChapterFiles.EXECUTOR.execute(() -> {
            File folder = null;
            try {
                List<Uri> scans = new ArrayList<>();
                List<ScanShareFiles.DigitalSection> text = new ArrayList<>();
                if (scope == 0) {
                    scans.add(previews.get(selected));
                    if (format == 2 && chapterId > 0) {
                        StudySaathiDatabase db = StudySaathiDatabase.getInstance(context);
                        List<SchoolBookChapterPageEntity> records = pages(db, chapterId, approved);
                        // Match the displayed scan, not an index that could have changed after
                        // an insertion. Refuse an ambiguous or stale selection.
                        SchoolBookChapterPageEntity match = null;
                        for (SchoolBookChapterPageEntity page : records) {
                            if (java.util.Objects.equals(scans.get(0), ScanPageUi.uri(page.getPersistentPageImagePath()))) {
                                if (match != null) throw new IOException("Page selection changed. Reopen the viewer.");
                                match = page;
                            }
                        }
                        if (match == null) throw new IOException("Page selection changed. Reopen the viewer.");
                        addDigitalPage(text, "", match);
                    }
                } else if (chapterId <= 0) {
                    scans.addAll(previews);
                } else {
                    StudySaathiDatabase db = StudySaathiDatabase.getInstance(context);
                    SchoolBookChapterEntity chapter = db.schoolBookChapterDao().getChapterByRowId(chapterId);
                    if (chapter == null) throw new IOException("Chapter is no longer available.");
                    if (scope == 1) addChapter(db, chapter, approved, scans, text);
                    else {
                        SchoolBookEntity book = db.schoolBookDao().getBookByRowId(chapter.getBookRowId());
                        if (book == null) throw new IOException("Subject is no longer available.");
                        List<SchoolBookEntity> books = approved
                                ? db.schoolBookDao().getActiveBooksForSubject(book.getSubjectRowId())
                                : db.schoolBookDao().getBooksForSubject(book.getSubjectRowId());
                        for (SchoolBookEntity item : books) {
                            List<SchoolBookChapterEntity> chapters = approved
                                    ? db.schoolBookChapterDao().getChildModeChaptersForBook(item.getBookRowId())
                                    : db.schoolBookChapterDao().getChaptersForBook(item.getBookRowId());
                            for (SchoolBookChapterEntity entry : chapters) addChapter(db, entry, approved, scans, text);
                        }
                    }
                }
                folder = ScanShareFiles.newFolder(context);
                List<File> files = format == 0 ? ScanShareFiles.images(context, folder, scans)
                        : Collections.singletonList(format == 1 ? ScanShareFiles.scanPdf(context, folder, scans)
                        : ScanShareFiles.digitalPdf(context, folder, text));
                ArrayList<Uri> attachments = new ArrayList<>();
                for (File file : files) attachments.add(FileProvider.getUriForFile(context,
                        context.getPackageName() + ".fileprovider", file));
                String mime = format == 0 ? "image/*" : "application/pdf";
                if (format == 0 && attachments.size() == 1) {
                    String actual = context.getContentResolver().getType(attachments.get(0));
                    if (actual != null && actual.startsWith("image/")) mime = actual;
                }
                Intent send = createSendIntent(context, attachments, mime);
                File exported = folder;
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) { ScanShareFiles.remove(exported); return; }
                    progress.dismiss();
                    try { activity.startActivity(Intent.createChooser(send, "Share with")); }
                    catch (RuntimeException error) {
                        ScanShareFiles.remove(exported);
                        Toast.makeText(activity, "No compatible sharing app available.", Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception | OutOfMemoryError error) {
                if (folder != null) ScanShareFiles.remove(folder);
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    progress.dismiss();
                    String message = error.getMessage();
                    Toast.makeText(activity, message == null ? "Could not prepare share." : message, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    public static Intent createSendIntent(android.content.Context context, ArrayList<Uri> attachments, String mime) {
        Intent send = new Intent(attachments.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE);
        send.setType(mime);
        if (attachments.size() == 1) send.putExtra(Intent.EXTRA_STREAM, attachments.get(0));
        else send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, attachments);
        ClipData clip = ClipData.newUri(context.getContentResolver(), "Study Saathi", attachments.get(0));
        for (int i = 1; i < attachments.size(); i++) clip.addItem(new ClipData.Item(attachments.get(i)));
        send.setClipData(clip);
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return send;
    }
}
