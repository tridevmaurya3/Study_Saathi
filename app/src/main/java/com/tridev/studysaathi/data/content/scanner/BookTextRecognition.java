package com.tridev.studysaathi.data.content.scanner;

import android.graphics.Rect;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

final class BookTextRecognition implements AutoCloseable {
    private final TextRecognizer latin = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
    private final TextRecognizer devanagari = TextRecognition.getClient(
            new DevanagariTextRecognizerOptions.Builder().build());

    Result read(InputImage image, boolean contents) throws IOException, InterruptedException {
        Task<Text> devTask = devanagari.process(image);
        Task<Text> latinTask = latin.process(image);
        try {
            // Wait for both engines so an error in one script cannot discard the other result.
            Tasks.await(Tasks.whenAllComplete(devTask, latinTask));
        } catch (java.util.concurrent.ExecutionException error) {
            throw new IOException("OCR could not complete.", error);
        }
        Text dev = devTask.isSuccessful() ? devTask.getResult() : null;
        Text lat = latinTask.isSuccessful() ? latinTask.getResult() : null;
        if (dev == null && lat == null) throw new IOException("Neither OCR engine could read this image.");
        String combined = OcrReadingOrder.combine(spans(lat), spans(dev), contents);
        return new Result(lat == null ? "" : lat.getText(), dev == null ? "" : dev.getText(), combined);
    }

    private static List<OcrReadingOrder.Span> spans(Text text) {
        List<OcrReadingOrder.Span> result = new ArrayList<>();
        if (text == null) return result;
        for (Text.TextBlock block : text.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                Rect rect = line.getBoundingBox();
                String value = line.getText().trim();
                if (rect != null && rect.width() > 0 && rect.height() > 0 && !value.isEmpty()) {
                    result.add(new OcrReadingOrder.Span(value, rect.left, rect.top, rect.right, rect.bottom));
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
