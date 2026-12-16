package com.tridev.studysaathi.data.content.storage;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.RectF;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Offline exports; source scans are never modified. Each export is isolated in app cache. */
public final class ScanShareFiles {
    private static final int WIDTH = 595, HEIGHT = 842, MARGIN = 32;
    private ScanShareFiles() {}

    public static File newFolder(Context context) throws IOException {
        File root = new File(context.getCacheDir(), "scan_share");
        if (!root.isDirectory() && !root.mkdirs()) throw new IOException("Share folder unavailable.");
        File[] old = root.listFiles();
        if (old != null) for (File file : old) {
            if (file.lastModified() < System.currentTimeMillis() - 24L * 60 * 60 * 1000) remove(file);
        }
        File folder = File.createTempFile("export-", ".tmp", root);
        if (!folder.delete() || !folder.mkdir()) throw new IOException("Share folder unavailable.");
        return folder;
    }

    public static void remove(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) remove(child);
        file.delete();
    }

    private static InputStream open(Context context, Uri uri) throws IOException {
        if (uri == null) throw new IOException("An original scan is missing.");
        InputStream input = context.getContentResolver().openInputStream(uri);
        if (input == null) throw new IOException("An original scan is unavailable.");
        return input;
    }

    public static List<File> images(Context context, File folder, List<Uri> scans) throws IOException {
        if (scans.isEmpty()) throw new IOException("No scanned pages to share.");
        List<File> files = new ArrayList<>();
        for (int i = 0; i < scans.size(); i++) {
            Uri uri = scans.get(i);
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream input = open(context, uri)) { BitmapFactory.decodeStream(input, null, bounds); }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw new IOException("Page " + (i + 1) + " is not a readable image.");
            String extension;
            switch (bounds.outMimeType == null ? "" : bounds.outMimeType) {
                case "image/jpeg": extension = ".jpg"; break;
                case "image/png": extension = ".png"; break;
                case "image/webp": extension = ".webp"; break;
                case "image/gif": extension = ".gif"; break;
                case "image/heif": case "image/heic": extension = ".heic"; break;
                default: throw new IOException("Unsupported image format on page " + (i + 1) + ".");
            }
            File target = new File(folder, String.format(java.util.Locale.US, "Page-%04d%s", i + 1, extension));
            try (InputStream input = open(context, uri); FileOutputStream output = new FileOutputStream(target)) {
                byte[] buffer = new byte[16384];
                for (int count; (count = input.read(buffer)) != -1;) output.write(buffer, 0, count);
            }
            files.add(target);
        }
        return files;
    }

    private static Bitmap decode(Context context, Uri uri) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream input = open(context, uri)) { BitmapFactory.decodeStream(input, null, options); }
        options.inSampleSize = 1;
        while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 2400) options.inSampleSize *= 2;
        options.inJustDecodeBounds = false;
        try (InputStream input = open(context, uri)) {
            Bitmap bitmap = BitmapFactory.decodeStream(input, null, options);
            if (bitmap == null) throw new IOException("An original scan could not be read.");
            return bitmap;
        }
    }

    public static File scanPdf(Context context, File folder, List<Uri> scans) throws IOException {
        if (scans.isEmpty()) throw new IOException("No scanned pages to share.");
        File target = new File(folder, "Scanned-pages.pdf");
        PdfDocument document = new PdfDocument();
        try {
            for (int i = 0; i < scans.size(); i++) {
                Bitmap bitmap = decode(context, scans.get(i));
                try {
                    drawImage(document, bitmap, i + 1);
                } finally { bitmap.recycle(); }
            }
            try (FileOutputStream out = new FileOutputStream(target)) { document.writeTo(out); }
        } finally { document.close(); }
        return target;
    }

    private static void drawImage(PdfDocument document, Bitmap bitmap, int number) {
        PdfDocument.Page page = document.startPage(new PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, number).create());
        try {
            page.getCanvas().drawColor(Color.WHITE);
            float scale = Math.min((WIDTH - 2f * MARGIN) / bitmap.getWidth(),
                    (HEIGHT - 2f * MARGIN) / bitmap.getHeight());
            float w = bitmap.getWidth() * scale, h = bitmap.getHeight() * scale;
            page.getCanvas().drawBitmap(bitmap, null, new RectF((WIDTH-w)/2, (HEIGHT-h)/2,
                    (WIDTH+w)/2, (HEIGHT+h)/2), new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG));
        } finally { document.finishPage(page); }
    }

    public static final class DigitalSection {
        public final String text;
        public final Uri diagram;
        public DigitalSection(String text, Uri diagram) { this.text = text; this.diagram = diagram; }
    }

    /** Uses Android text shaping (including Hindi/Sanskrit) and paginates at line boundaries. */
    public static File digitalPdf(Context context, File folder, List<DigitalSection> sections) throws IOException {
        File target = new File(folder, "Digital-content.pdf");
        TextPaint paint = new TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.BLACK);
        paint.setTextSize(13);
        int pageNumber = 0;
        PdfDocument document = new PdfDocument();
        try {
            for (DigitalSection item : sections) {
                String section = item.text;
                if (section != null && !section.trim().isEmpty()) {
                    StaticLayout layout = StaticLayout.Builder.obtain(section, 0, section.length(), paint, WIDTH - 2 * MARGIN)
                            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(3, 1).build();
                    int line = 0;
                    while (line < layout.getLineCount()) {
                        int top = layout.getLineTop(line), end = line + 1;
                        while (end < layout.getLineCount() && layout.getLineBottom(end) - top <= HEIGHT - 2 * MARGIN) end++;
                        int bottom = layout.getLineBottom(end - 1);
                        PdfDocument.Page page = document.startPage(new PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, ++pageNumber).create());
                        try {
                            page.getCanvas().drawColor(Color.WHITE);
                            page.getCanvas().save();
                            page.getCanvas().clipRect(MARGIN, MARGIN, WIDTH - MARGIN, MARGIN + bottom - top);
                            page.getCanvas().translate(MARGIN, MARGIN - top);
                            layout.draw(page.getCanvas());
                            page.getCanvas().restore();
                        } finally { document.finishPage(page); }
                        line = end;
                    }
                }
                if (item.diagram != null) {
                    Bitmap bitmap = decode(context, item.diagram);
                    try { drawImage(document, bitmap, ++pageNumber); }
                    finally { bitmap.recycle(); }
                }
            }
            if (pageNumber == 0) throw new IOException("No digital content is available.");
            try (FileOutputStream out = new FileOutputStream(target)) { document.writeTo(out); }
        } finally { document.close(); }
        return target;
    }
}
