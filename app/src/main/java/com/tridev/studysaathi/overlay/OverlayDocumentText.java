package com.tridev.studysaathi.overlay;

import android.content.ContentResolver;
import android.database.Cursor;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.util.Xml;

import androidx.annotation.RequiresApi;

import org.xmlpull.v1.XmlPullParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class OverlayDocumentText {
    private static final int MAX_CHARACTERS = 8500;
    private static final int MAX_DOCX_BYTES = 2 * 1024 * 1024;

    public final String name;
    public final String text;

    private OverlayDocumentText(String name, String text) {
        this.name = name;
        this.text = text;
    }

    public static OverlayDocumentText read(ContentResolver resolver, Uri uri) throws Exception {
        String name = "Document";
        long size = -1;
        try (Cursor cursor = resolver.query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                String value = cursor.getString(0);
                if (value != null && !value.trim().isEmpty()) {
                    name = value.replace('\r', ' ').replace('\n', ' ').trim();
                }
                if (!cursor.isNull(1)) size = cursor.getLong(1);
            }
        }
        String mime = resolver.getType(uri);
        String extension = name.toLowerCase(Locale.ROOT);
        String content;
        if ("application/pdf".equals(mime) || extension.endsWith(".pdf")) {
            if (size > 25L * 1024 * 1024) throw new IOException("Choose a smaller PDF.");
            content = readPdf(resolver, uri);
        } else {
            try (InputStream input = resolver.openInputStream(uri)) {
                if (input == null) throw new IOException("The file could not be opened.");
                if (extension.endsWith(".docx") || ("application/vnd.openxmlformats-officedocument"
                        + ".wordprocessingml.document").equals(mime)) {
                    if (size > MAX_DOCX_BYTES) throw new IOException("Choose a smaller DOCX.");
                    content = readDocx(input);
                } else if ("text/plain".equals(mime) || extension.endsWith(".txt")) {
                    content = readPlainText(input);
                } else {
                    throw new IOException("Select a TXT, DOCX or readable PDF file.");
                }
            }
        }
        if (content.trim().isEmpty()) {
            throw new IOException("This document has no selectable text. Use a photo for a scanned page.");
        }
        return new OverlayDocumentText(name, content.trim());
    }

    private static String readPlainText(InputStream input) throws IOException {
        InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8);
        StringBuilder text = new StringBuilder();
        char[] block = new char[512];
        int length;
        while (text.length() < MAX_CHARACTERS && (length = reader.read(block, 0,
                Math.min(block.length, MAX_CHARACTERS - text.length()))) != -1) {
            text.append(block, 0, length);
        }
        return text.toString();
    }

    private static String readDocx(InputStream input) throws Exception {
        // Read only the main XML document, with both compressed and expanded reads bounded.
        byte[] file = readBounded(input);
        try (ZipInputStream zip = new ZipInputStream(new java.io.ByteArrayInputStream(file))) {
            ZipEntry entry;
            int expandedTotal = 0;
            byte[] buffer = new byte[4096];
            while ((entry = zip.getNextEntry()) != null) {
                boolean document = "word/document.xml".equals(entry.getName());
                java.io.ByteArrayOutputStream xml = document ? new java.io.ByteArrayOutputStream() : null;
                int length;
                while ((length = zip.read(buffer)) != -1) {
                    expandedTotal += length;
                    if (expandedTotal > MAX_DOCX_BYTES) throw new IOException("DOCX is too large.");
                    if (xml != null) xml.write(buffer, 0, length);
                }
                if (xml == null) continue;
                XmlPullParser parser = Xml.newPullParser();
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false);
                parser.setInput(new java.io.ByteArrayInputStream(xml.toByteArray()), null);
                StringBuilder text = new StringBuilder();
                while (parser.next() != XmlPullParser.END_DOCUMENT && text.length() < MAX_CHARACTERS) {
                    String name = parser.getName();
                    if (parser.getEventType() == XmlPullParser.START_TAG
                            && ("t".equals(name) || "w:t".equals(name))) {
                        append(text, parser.nextText());
                    } else if (parser.getEventType() == XmlPullParser.END_TAG
                            && ("p".equals(name) || "w:p".equals(name))) {
                        append(text, "\n");
                    }
                }
                return text.toString();
            }
        }
        return "";
    }

    private static byte[] readBounded(InputStream input) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int length;
        while ((length = input.read(buffer)) != -1) {
            if (out.size() + length > MAX_DOCX_BYTES) throw new IOException("DOCX is too large.");
            out.write(buffer, 0, length);
        }
        return out.toByteArray();
    }

    private static String readPdf(ContentResolver resolver, Uri uri) throws Exception {
        ParcelFileDescriptor file = resolver.openFileDescriptor(uri, "r");
        if (file == null) throw new IOException("The PDF could not be opened.");
        StringBuilder text = new StringBuilder();
        try (ParcelFileDescriptor descriptor = file; PdfRenderer pdf = new PdfRenderer(descriptor)) {
            if (pdf.getPageCount() > 20) throw new IOException("Select a PDF with at most 20 pages for Floating AI.");
            for (int i = 0; i < pdf.getPageCount(); i++) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
                try (PdfRenderer.Page page = pdf.openPage(i)) {
                    String source = Build.VERSION.SDK_INT >= 35 ? textLayer(page) : "";
                    if (source.trim().isEmpty()) {
                        float factor = Math.min(2f, 1800f / Math.max(page.getWidth(), page.getHeight()));
                        android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(
                                Math.max(1, Math.round(page.getWidth() * factor)),
                                Math.max(1, Math.round(page.getHeight() * factor)), android.graphics.Bitmap.Config.ARGB_8888);
                        try {
                            bitmap.eraseColor(android.graphics.Color.WHITE);
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                            source = com.tridev.studysaathi.data.content.scanner.StructuredPageRecognizer.recognize(bitmap);
                        } finally { bitmap.recycle(); }
                    }
                    String block = "Saved chapter page " + (i + 1) + "\n"
                            + com.tridev.studysaathi.data.content.structured.StructuredOcr.upgradeStoredText(source) + "\n\n";
                    if (text.length() + block.length() > MAX_CHARACTERS)
                        throw new IOException("PDF text exceeds the AI attachment limit. Split it into smaller files.");
                    text.append(block);
                }
            }
        }
        return text.toString();
    }

    @RequiresApi(35)
    private static String textLayer(PdfRenderer.Page page) {
        StringBuilder text = new StringBuilder();
        for (android.graphics.pdf.content.PdfPageTextContent item : page.getTextContents()) {
            if (item.getText() != null) text.append(item.getText()).append('\n');
        }
        return text.toString();
    }

    private static void append(StringBuilder result, String fragment) {
        result.append(fragment, 0, Math.min(fragment.length(), MAX_CHARACTERS - result.length()));
    }
}

