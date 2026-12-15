package com.tridev.studysaathi.data.content.scanner;

import android.graphics.Bitmap;

/** Increases the separation between dark type and unevenly lit paper on small photographed pages. */
final class SanskritContentsImage {
    private SanskritContentsImage() {}

    static Bitmap normalize(Bitmap image) {
        int width = image.getWidth();
        int height = image.getHeight();
        int[] pixels = new int[width * height];
        image.getPixels(pixels, 0, width, 0, 0, width, height);
        int[] histogram = new int[256];
        for (int i = 0; i < pixels.length; i++) {
            int color = pixels[i];
            int r = color >> 16 & 255;
            int g = color >> 8 & 255;
            int b = color & 255;
            int gray = (r * 77 + g * 150 + b * 29) >> 8;
            pixels[i] = gray;
            histogram[gray]++;
        }
        int low = percentile(histogram, pixels.length / 100);
        int high = percentile(histogram, pixels.length * 95 / 100);
        if (high - low < 36) return null;
        int[] output = new int[pixels.length];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int i = y * width + x;
                int value = pixels[i];
                if (x > 1 && x < width - 2 && y > 1 && y < height - 2) {
                    int surrounding = (pixels[i - 2] + pixels[i + 2]
                            + pixels[i - 2 * width] + pixels[i + 2 * width]) / 4;
                    value += (value - surrounding) * 3 / 4;
                }
                int gray = Math.max(0, Math.min(255, (value - low) * 255 / (high - low)));
                output[i] = 0xff000000 | gray * 0x010101;
            }
        }
        return Bitmap.createBitmap(output, width, height, Bitmap.Config.ARGB_8888);
    }

    private static int percentile(int[] histogram, int count) {
        int observed = 0;
        for (int i = 0; i < histogram.length; i++) {
            observed += histogram[i];
            if (observed > count) return i;
        }
        return 255;
    }
}
