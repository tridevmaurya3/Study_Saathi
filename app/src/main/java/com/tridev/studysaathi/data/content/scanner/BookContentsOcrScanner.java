package com.tridev.studysaathi.data.content.scanner;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.mlkit.vision.common.InputImage;
import com.tridev.studysaathi.data.content.model.BookContentsScanResult;
import com.tridev.studysaathi.data.content.parser.BookContentsTextParser;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class BookContentsOcrScanner implements AutoCloseable {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public void scanFromUri(@NonNull Context context, long bookRowId, @NonNull Uri imageUri,
                            @Nullable String sourceImagePath, @NonNull ScanCallback callback) {
        Context app = context.getApplicationContext();
        executor.execute(() -> {
            BookContentsScanResult result;
            try (BookTextRecognition recognition = new BookTextRecognition()) {
                InputImage image = InputImage.fromFilePath(app, imageUri);
                BookTextRecognition.Result text = recognition.read(image, true);
                result = BookContentsTextParser.parse(bookRowId, sourceImagePath, text.combined);
            } catch (IOException | RuntimeException error) {
                result = BookContentsScanResult.failure(bookRowId, sourceImagePath,
                        "This contents page could not be read. Check the crop and try again.");
            } catch (InterruptedException cancelled) {
                Thread.currentThread().interrupt();
                return;
            }
            BookContentsScanResult delivered = result;
            main.post(() -> callback.onScanCompleted(delivered));
        });
    }

    @Override public void close() {
        executor.shutdownNow();
    }

    public interface ScanCallback {
        void onScanCompleted(@NonNull BookContentsScanResult result);
    }
}
