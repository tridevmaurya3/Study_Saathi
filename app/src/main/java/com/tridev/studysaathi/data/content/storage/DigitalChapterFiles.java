package com.tridev.studysaathi.data.content.storage;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.AtomicFile;
import android.util.Base64;
import android.util.Base64OutputStream;
import android.text.TextUtils;

import com.tridev.studysaathi.data.local.entity.SchoolBookChapterPageEntity;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class DigitalChapterFiles {
    public static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private DigitalChapterFiles() {}

    public static File localScan(Context context, String scanPath) throws IOException {
        File root = new File(context.getFilesDir(), "book_learning_pages").getCanonicalFile();
        File scan = new File(scanPath).getCanonicalFile();
        if (!scan.getPath().startsWith(root.getPath() + File.separator) || !scan.isFile()) {
            throw new IOException("Original scan is unavailable.");
        }
        return scan;
    }

    private static File diagram(Context context, String scanPath) throws IOException {
        File root = new File(context.getFilesDir(), "book_learning_pages").getCanonicalFile();
        File scan = new File(scanPath).getCanonicalFile();
        if (!scan.getPath().startsWith(root.getPath() + File.separator)) throw new IOException("Invalid diagram path.");
        return new File(scan.getPath() + ".diagram.jpg");
    }

    public static Bitmap readDiagram(Context context, String scanPath) {
        try {
            return BitmapFactory.decodeFile(diagram(context, scanPath).getAbsolutePath());
        } catch (IOException error) {
            return null;
        }
    }

    public static void saveDiagram(Context context, String scanPath, Bitmap crop) throws IOException {
        AtomicFile image = new AtomicFile(diagram(context, scanPath));
        FileOutputStream output = image.startWrite();
        try {
            if (!crop.compress(Bitmap.CompressFormat.JPEG, 88, output)) {
                throw new IOException("Diagram could not be encoded.");
            }
            image.finishWrite(output);
        } catch (IOException | RuntimeException error) {
            image.failWrite(output);
            throw error;
        }
    }

    public static File export(Context context, String title, List<SchoolBookChapterPageEntity> pages)
            throws IOException {
        File root = new File(context.getCacheDir(), "digital_chapters");
        if (!root.isDirectory() && !root.mkdirs()) throw new IOException("Export folder unavailable.");
        File target = File.createTempFile("chapter-", ".html", root);
        boolean complete = false;
        try {
            try (FileOutputStream out = new FileOutputStream(target)) {
                write(out, "<!doctype html><html><meta charset=\"utf-8\"><meta name=\"viewport\" "
                        + "content=\"width=device-width,initial-scale=1\"><title>"
                        + TextUtils.htmlEncode(title)
                        + "</title><style>body{font:1.05rem/1.6 system-ui;margin:auto;max-width:45rem;"
                        + "padding:1rem;color:#182230;background:#f7f9fc}article{background:white;"
                        + "padding:1rem;margin:1rem 0;border:1px solid #d6dee9;border-radius:1rem}"
                        + "p{white-space:pre-wrap}.ocr-table{overflow:auto}table{border-collapse:collapse;width:max-content;min-width:100%}td{border:1px solid #d6dee9;padding:.35rem .55rem;text-align:center;max-width:10rem;overflow-wrap:anywhere}tr:nth-child(odd){background:#f0f4fa}.ocr-heading,.ocr-question{background:#eaf2ff;color:#2457c5;padding:.6rem;border-radius:.6rem}.ocr-note,.ocr-activity,.ocr-verse{background:#fff8e8;padding:.6rem;border-radius:.6rem}.ocr-definition{background:#eaf8f8;padding:.6rem;border-radius:.6rem}.ocr-equation{background:#f6f0fc;text-align:center;padding:.6rem;border-radius:.6rem}.ocr-verse,.ocr-caption{text-align:center}.ocr-caption{color:#566273;font-size:.9rem}.ocr-options div{display:flex;flex-wrap:wrap;gap:.4rem;margin:.25rem 0}.ocr-options span{flex:1 1 10rem;background:#f0f4fa;border:1px solid #d6dee9;border-radius:.5rem;padding:.45rem;white-space:pre-wrap}img{max-width:100%}a{color:#2457c5}</style><h1>"
                        + TextUtils.htmlEncode(title) + "</h1><nav><ol>");
                for (SchoolBookChapterPageEntity page : pages) {
                    write(out, "<li><a href=\"#page-" + page.getChapterPageRowId() + "\">"
                            + TextUtils.htmlEncode(page.getPageTitle()) + " · "
                            + page.getSourceDocumentPageNumber() + "</a></li>");
                }
                write(out, "</ol></nav>");
                for (SchoolBookChapterPageEntity page : pages) {
                    write(out, "<article id=\"page-" + page.getChapterPageRowId() + "\"><small>"
                            + page.getSourceDocumentPageNumber() + "</small><h2>"
                            + TextUtils.htmlEncode(page.getPageTitle()) + "</h2>"
                            + com.tridev.studysaathi.data.content.structured.StructuredOcr.html(readableText(page)));
                    File figure;
                    try {
                        figure = diagram(context, page.getPersistentPageImagePath());
                    } catch (IOException missing) {
                        figure = null;
                    }
                    if (figure != null && figure.isFile()) {
                        write(out, "<img alt=\"Chapter diagram\" src=\"data:image/jpeg;base64,");
                        try (FileInputStream input = new FileInputStream(figure);
                             Base64OutputStream encoded = new Base64OutputStream(out,
                                     Base64.NO_WRAP | Base64.NO_CLOSE)) {
                            byte[] buffer = new byte[8192];
                            int size;
                            while ((size = input.read(buffer)) != -1) encoded.write(buffer, 0, size);
                        }
                        write(out, "\">");
                    }
                    try {
                        File original = localScan(context, page.getPersistentPageImagePath());
                        write(out, "<details open><summary>Original scanned page</summary><img alt=\"Original scanned page\" src=\"data:image/jpeg;base64,");
                        try (FileInputStream input = new FileInputStream(original);
                             Base64OutputStream encoded = new Base64OutputStream(out, Base64.NO_WRAP | Base64.NO_CLOSE)) {
                            byte[] buffer = new byte[8192]; int size;
                            while ((size = input.read(buffer)) != -1) encoded.write(buffer, 0, size);
                        }
                        write(out, "\"></details>");
                    } catch (IOException missing) {
                        write(out, "<p>Original scan unavailable.</p>");
                    }
                    write(out, "</article>");
                }
                write(out, "</html>");
            }
            complete = true;
            return target;
        } finally {
            if (!complete) target.delete();
        }
    }

    public static String readableText(SchoolBookChapterPageEntity page) {
        if (!page.getRawOcrText().trim().isEmpty()) return page.getRawOcrText();
        StringBuilder text = new StringBuilder();
        for (String part : new String[]{page.getIntroductionEnglish(), page.getIntroductionHindi(),
                page.getExplanationEnglish(), page.getExplanationHindi(), page.getKeyPointsEnglish(),
                page.getKeyPointsHindi(), page.getExamplesEnglish(), page.getExamplesHindi(),
                page.getSummaryEnglish(), page.getSummaryHindi()}) {
            if (!part.trim().isEmpty()) {
                if (text.length() > 0) text.append("\n\n");
                text.append(part);
            }
        }
        return text.toString();
    }

    private static void write(FileOutputStream out, String text) throws IOException {
        out.write(text.getBytes(StandardCharsets.UTF_8));
    }
}

