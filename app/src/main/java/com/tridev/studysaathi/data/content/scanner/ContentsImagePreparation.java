package com.tridev.studysaathi.data.content.scanner;

import android.graphics.Bitmap;
import com.google.mlkit.vision.common.InputImage;

final class ContentsImagePreparation {
    private static final int SMALL_IMAGE_EDGE = 720;
    private static final int TARGET_EDGE = 1200;
    private static final int MAX_EDGE = 2200;

    private ContentsImagePreparation() {}

    static Bitmap enlarge(InputImage image) {
        Bitmap original = image.getBitmapInternal();
        if (original == null || image.getFormat() != InputImage.IMAGE_FORMAT_BITMAP) return null;
        int width = original.getWidth();
        int height = original.getHeight();
        int shortEdge = Math.min(width, height);
        if (shortEdge >= SMALL_IMAGE_EDGE) return null;
        float scale = Math.min(3f,
                Math.min((float) TARGET_EDGE / shortEdge, (float) MAX_EDGE / Math.max(width, height)));
        if (scale <= 1f) return null;
        int scaledWidth = Math.round(width * scale);
        int scaledHeight = Math.round(height * scale);
        return Bitmap.createScaledBitmap(original, scaledWidth, scaledHeight, true);
    }
}
