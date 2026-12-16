package com.tridev.studysaathi.data.content.scanner;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import com.google.mlkit.vision.common.InputImage;
import java.io.IOException;

/** Reuses the shared offline OCR pipeline without changing the source scan. Call off UI thread. */
public final class StructuredPageRecognizer {
    private StructuredPageRecognizer() {}
    public static String recognize(Bitmap bitmap) throws IOException, InterruptedException {
        if (bitmap == null || bitmap.isRecycled()) throw new IOException("Original page is unavailable.");
        try (BookTextRecognition recognition = new BookTextRecognition()) {
            String text = recognition.read(InputImage.fromBitmap(bitmap, 0), false).combined;
            if (text.trim().isEmpty()) throw new IOException("No readable text found on this page.");
            return text;
        }
    }
    /** Formats already recognized ML Kit results without starting another engine. */
    public static String format(com.google.mlkit.vision.text.Text latin, com.google.mlkit.vision.text.Text devanagari) {
        return BookTextRecognition.structured(latin, devanagari);
    }
    public static String recognizeFile(String path) throws IOException, InterruptedException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, options);
        if (options.outWidth <= 0 || options.outHeight <= 0) throw new IOException("Original scan is missing or unreadable.");
        options.inSampleSize = 1;
        while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 3200) options.inSampleSize *= 2;
        options.inJustDecodeBounds = false;
        Bitmap bitmap = BitmapFactory.decodeFile(path, options);
        try { return recognize(bitmap); }
        finally { if (bitmap != null) bitmap.recycle(); }
    }
}
