package com.tridev.studysaathi.data.content.scanner;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.google.mlkit.vision.common.InputImage;
import com.tridev.studysaathi.data.content.model.BookContentsScanResult;
import com.tridev.studysaathi.data.content.parser.BookContentsTextParser;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class SanskritScanTest {
    @Test public void readsSanskritAndTheSeparatePageColumnFromAnImage() throws Exception {
        Bitmap image = Bitmap.createBitmap(1450, 580, Bitmap.Config.ARGB_8888);
        try (BookTextRecognition recognition = new BookTextRecognition()) {
            Canvas canvas = new Canvas(image);
            canvas.drawColor(Color.WHITE);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setColor(Color.BLACK);
            paint.setTextSize(62);
            canvas.drawText("पाठ-सूची", 500, 90, paint);
            canvas.drawText("1. संस्कृत वर्णमाला", 70, 200, paint);
            canvas.drawText("6", 1300, 200, paint);
            canvas.drawText("2. पूर्ण संख्याएँ", 70, 315, paint);
            canvas.drawText("27", 1300, 315, paint);
            canvas.drawText("3. Playing with Numbers", 70, 430, paint);
            canvas.drawText("40", 1300, 430, paint);
            BookTextRecognition.Result text = recognition.read(InputImage.fromBitmap(image, 0), true);
            BookContentsScanResult result = BookContentsTextParser.parse(1, "test_scan.jpg", text.combined);
            assertTrue(text.combined, text.combined.contains("संस्कृत"));
            assertEquals(text.combined, 3, result.getChapterCandidates().size());
            assertEquals(text.combined, 6, result.getChapterCandidates().get(0).getStartPageNumber());
            assertEquals(text.combined, 27, result.getChapterCandidates().get(1).getStartPageNumber());
            assertEquals(text.combined, 40, result.getChapterCandidates().get(2).getStartPageNumber());
        } finally {
            image.recycle();
        }
    }
}
