package com.tridev.studysaathi.data.content.scanner;

import android.graphics.Bitmap;
import android.graphics.Point;
import android.graphics.Rect;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import com.tridev.studysaathi.data.content.parser.BookContentsTextParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

final class BookTextRecognition implements AutoCloseable {
    private static final Pattern PAGE_DIGITS = Pattern.compile("\\p{Nd}{1,4}");
    private final TextRecognizer latin = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
    private final TextRecognizer devanagari = TextRecognition.getClient(
            new DevanagariTextRecognizerOptions.Builder().build());

    Result read(InputImage image, boolean contents) throws IOException, InterruptedException {
        Result original = read(image, contents, false);
        if (contents) return original;
        Bitmap source = image.getBitmapInternal();
        if (source == null || source.getWidth() < 2 || source.getHeight() < 2
                || source.getWidth() * (long) source.getHeight() > 11000000L) return original;
        Bitmap enhanced = null;
        try {
            enhanced = Bitmap.createBitmap(source.getWidth(),source.getHeight(),Bitmap.Config.ARGB_8888);
            android.graphics.Canvas canvas = new android.graphics.Canvas(enhanced);
            android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
            android.graphics.ColorMatrix matrix = new android.graphics.ColorMatrix(new float[]{
                1.25f,0,0,0,-22, 0,1.25f,0,0,-22, 0,0,1.25f,0,-22, 0,0,0,1,0});
            paint.setColorFilter(new android.graphics.ColorMatrixColorFilter(matrix));
            canvas.drawBitmap(source,0,0,paint);
            Result second = read(InputImage.fromBitmap(enhanced,image.getRotationDegrees()),false,false);
            String accepted = com.tridev.studysaathi.data.content.structured.StructuredOcr.selectAutomaticReread(original.combined,second.combined);
            return new Result(original.latin,original.devanagari,accepted);
        } catch (IOException | RuntimeException failure) {
            return original;
        } finally { if(enhanced!=null)enhanced.recycle(); }
    }

    Result readSanskritContents(InputImage image) throws IOException, InterruptedException {
        return read(image, true, true);
    }

    private Result read(InputImage image, boolean contents, boolean sanskrit)
            throws IOException, InterruptedException {
        Bitmap enlarged = contents ? ContentsImagePreparation.enlarge(image) : null;
        InputImage input = enlarged == null ? image : InputImage.fromBitmap(enlarged, image.getRotationDegrees());
        Task<Text> devTask = devanagari.process(input);
        Task<Text> latinTask = latin.process(input);
        try {
            // Wait for both engines so an error in one script cannot discard the other result.
            Tasks.await(Tasks.whenAllComplete(devTask, latinTask));
        } catch (java.util.concurrent.ExecutionException error) {
            throw new IOException("OCR could not complete.", error);
        }
        Text dev = devTask.isSuccessful() ? devTask.getResult() : null;
        Text lat = latinTask.isSuccessful() ? latinTask.getResult() : null;
        try {
            if (dev == null && lat == null) throw new IOException("Neither OCR engine could read this image.");
            List<OcrReadingOrder.Span> latinLines = contents ? spans(lat) : elements(lat);
            List<OcrReadingOrder.Span> devanagariLines = contents ? spans(dev) : elements(dev);
            if (sanskrit) {
                devanagariLines = refineSanskritTitles(input, enlarged != null, latinLines, devanagariLines);
            }
            String combined = OcrReadingOrder.combine(latinLines, devanagariLines, contents);
            if (contents && input.getRotationDegrees() == 0
                    && BookContentsTextParser.hasCandidateWithoutPage(combined)) {
                List<OcrReadingOrder.Span> recovered = readPageNumberColumn(
                        input.getBitmapInternal(), latinLines, devanagariLines);
                if (!recovered.isEmpty()) {
                    latinLines.addAll(recovered);
                    combined = OcrReadingOrder.combine(latinLines, devanagariLines, true);
                }
            }
            return new Result(lat == null ? "" : lat.getText(), dev == null ? "" : dev.getText(), combined);
        } finally {
            if (enlarged != null) enlarged.recycle();
        }
    }

    private List<OcrReadingOrder.Span> refineSanskritTitles(InputImage input, boolean smallPhoto,
            List<OcrReadingOrder.Span> latinLines, List<OcrReadingOrder.Span> devanagariLines)
            throws InterruptedException {
        List<OcrReadingOrder.Span> contrastLatin = java.util.Collections.emptyList();
        List<OcrReadingOrder.Span> contrastDevanagari = java.util.Collections.emptyList();
        Bitmap source = input.getBitmapInternal();
        Bitmap contrast = smallPhoto && source != null ? SanskritContentsImage.normalize(source) : null;
        if (contrast != null) {
            InputImage enhanced = InputImage.fromBitmap(contrast, input.getRotationDegrees());
            Task<Text> nativePass = devanagari.process(enhanced);
            Task<Text> glossPass = latin.process(enhanced);
            try {
                Tasks.await(Tasks.whenAllComplete(nativePass, glossPass));
                if (nativePass.isSuccessful()) contrastDevanagari = spans(nativePass.getResult());
                if (glossPass.isSuccessful()) contrastLatin = spans(glossPass.getResult());
                contrast.recycle();
            } catch (java.util.concurrent.ExecutionException ignored) {
                // The original OCR passes still have usable data to review.
            }
        }
        return SanskritContentsTitles.refine(devanagariLines, latinLines, contrastDevanagari, contrastLatin);
    }

    private List<OcrReadingOrder.Span> readPageNumberColumn(
            Bitmap bitmap, List<OcrReadingOrder.Span> latinLines, List<OcrReadingOrder.Span> devanagariLines)
            throws InterruptedException {
        List<OcrReadingOrder.Span> recovered = new ArrayList<>();
        if (bitmap == null) return recovered;
        List<OcrReadingOrder.Span> digits = new ArrayList<>();
        for (List<OcrReadingOrder.Span> lines : java.util.Arrays.asList(latinLines, devanagariLines)) {
            for (OcrReadingOrder.Span line : lines) {
                if (line.left >= bitmap.getWidth() * .65 && PAGE_DIGITS.matcher(line.text).matches()) {
                    digits.add(line);
                }
            }
        }
        if (digits.size() < 2) return recovered;
        digits.sort(java.util.Comparator.comparingInt(line -> line.right));
        int column = digits.get(digits.size() / 2).right;
        int margin = Math.max(20, Math.round(bitmap.getWidth() * .07f));
        long aligned = digits.stream().filter(line -> Math.abs(column - line.right) <= margin).count();
        if (aligned < 2) return recovered;
        int left = Math.max(0, column - 2 * margin);
        int right = Math.min(bitmap.getWidth(), column + margin);
        Bitmap strip = Bitmap.createBitmap(bitmap, left, 0, right - left, bitmap.getHeight());
        Bitmap magnified = strip;
        float scale = Math.min(1.7f, 2800f / strip.getHeight());
        if (scale > 1f) {
            magnified = Bitmap.createScaledBitmap(strip, Math.round(strip.getWidth() * scale),
                    Math.round(strip.getHeight() * scale), true);
        }
        boolean finished = false;
        try {
            Text result = Tasks.await(latin.process(InputImage.fromBitmap(magnified, 0)));
            finished = true;
            float ratioX = (float) strip.getWidth() / magnified.getWidth();
            float ratioY = (float) strip.getHeight() / magnified.getHeight();
            for (OcrReadingOrder.Span line : spans(result)) {
                int restoredRight = left + Math.round(line.right * ratioX);
                if (!PAGE_DIGITS.matcher(line.text).matches() || Math.abs(restoredRight - column) > margin) {
                    continue;
                }
                OcrReadingOrder.Span restored = new OcrReadingOrder.Span(line.text,
                        left + Math.round(line.left * ratioX), Math.round(line.top * ratioY),
                        restoredRight, Math.round(line.bottom * ratioY), line.slope);
                boolean alreadyRead = digits.stream().anyMatch(existing ->
                        Math.abs(existing.centerY() - restored.centerY())
                                <= Math.max(existing.height(), restored.height()) * .65);
                if (!alreadyRead) recovered.add(restored);
            }
        } catch (java.util.concurrent.ExecutionException | RuntimeException ignored) {
            finished = true;
        } finally {
            if (finished && magnified != strip) magnified.recycle();
            if ((finished || magnified != strip) && strip != bitmap) strip.recycle();
        }
        return recovered;
    }

    /** Chapter pages use element geometry; contents retain their specialized line parser. */
    static String structured(Text latin, Text dev) {
        return OcrReadingOrder.combine(elements(latin), elements(dev), false);
    }

    private static List<OcrReadingOrder.Span> elements(Text text) {
        List<OcrReadingOrder.Span> result = new ArrayList<>();
        if (text == null) return result;
        for (Text.TextBlock block : text.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                Point[] corners = line.getCornerPoints();
                double slope = corners == null || corners.length < 2 || corners[1].x <= corners[0].x
                        ? 0 : (double)(corners[1].y - corners[0].y) / (corners[1].x - corners[0].x);
                List<Text.Element> parts = line.getElements();
                boolean found = false;
                for (Text.Element element : parts) {
                    Rect r = element.getBoundingBox();
                    String value = element.getText().trim();
                    if (r == null || r.width() <= 0 || r.height() <= 0 || value.isEmpty()) continue;
                    result.add(new OcrReadingOrder.Span(value, r.left, r.top, r.right, r.bottom, slope));
                    found = true;
                }
                if (!found) {
                    Rect r = line.getBoundingBox();
                    String value = line.getText().trim();
                    if (r != null && r.width() > 0 && r.height() > 0 && !value.isEmpty())
                        result.add(new OcrReadingOrder.Span(value, r.left, r.top, r.right, r.bottom, slope));
                }
            }
        }
        return result;
    }

    private static List<OcrReadingOrder.Span> spans(Text text) {
        List<OcrReadingOrder.Span> result = new ArrayList<>();
        if (text == null) return result;
        for (Text.TextBlock block : text.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                Rect rect = line.getBoundingBox();
                String value = line.getText().trim();
                if (rect != null && rect.width() > 0 && rect.height() > 0 && !value.isEmpty()) {
                    Point[] corners = line.getCornerPoints();
                    double slope = corners == null || corners.length < 2
                            || corners[1].x <= corners[0].x ? 0
                            : (double) (corners[1].y - corners[0].y) / (corners[1].x - corners[0].x);
                    result.add(new OcrReadingOrder.Span(value, rect.left, rect.top, rect.right, rect.bottom, slope));
                }
            }
        }
        return result;
    }

    @Override public void close() {
        latin.close();
        devanagari.close();
    }

    static final class Result {
        final String latin;
        final String devanagari;
        final String combined;

        Result(String latin, String devanagari, String combined) {
            this.latin = latin;
            this.devanagari = devanagari;
            this.combined = combined;
        }
    }
}
