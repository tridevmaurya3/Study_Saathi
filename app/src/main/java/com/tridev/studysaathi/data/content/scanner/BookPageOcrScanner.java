package com.tridev.studysaathi.data.content.scanner;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.NonNull;
import com.google.mlkit.vision.common.InputImage;
import com.tridev.studysaathi.data.content.importer.BookDocumentPageExtractor;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class BookPageOcrScanner {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private Future<?> currentScan;

    public void scanPages(@NonNull BookDocumentPageExtractor.ExtractionResult extraction,
                          @NonNull ScanCallback callback) {
        cancel();
        currentScan = executor.submit(() -> recognizePages(extraction, callback));
    }

    public void cancel() {
        if (currentScan != null) currentScan.cancel(true);
    }

    public void close() {
        cancel();
        executor.shutdownNow();
    }

    private void recognizePages(BookDocumentPageExtractor.ExtractionResult extraction,
                                ScanCallback callback) {
        List<String> paths = extraction.getOrderedPageImagePaths();
        List<PageOcrText> pages = new ArrayList<>();
        try (BookTextRecognition recognition = new BookTextRecognition()) {
            if (paths.isEmpty()) throw new IOException("No book pages were found.");
            for (int index = 0; index < paths.size(); index++) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
                String path = paths.get(index);
                Bitmap bitmap = decode(path);
                if (bitmap == null) throw new IOException("Could not open scanned page " + (index + 1));
                BookTextRecognition.Result text = recognition.read(InputImage.fromBitmap(bitmap, 0), false);
                bitmap.recycle();
                int pageNumber = index + 1;
                pages.add(new PageOcrText(pageNumber, path, text.latin, text.devanagari, text.combined));
                main.post(() -> callback.onProgress(pageNumber, paths.size()));
            }
            BookOcrResult result = new BookOcrResult(extraction.getRequestId(),
                    extraction.getSchoolBookRowId(), pages);
            main.post(() -> callback.onSuccess(result));
        } catch (InterruptedException cancelled) {
            Thread.currentThread().interrupt();
            main.post(callback::onCancelled);
        } catch (IOException | RuntimeException error) {
            main.post(() -> callback.onError(error));
        }
    }

    private static Bitmap decode(String path) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, options);
        options.inSampleSize = 1;
        while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 3200) {
            options.inSampleSize *= 2;
        }
        options.inJustDecodeBounds = false;
        return BitmapFactory.decodeFile(path, options);
    }

    /** Source-preserving reanalysis of one already saved page. */
    public static BookOcrResult fromSavedText(String originalPath, String text, int sourcePage) {
        PageOcrText page = new PageOcrText(Math.max(1,sourcePage), originalPath, "", "", text);
        return new BookOcrResult("saved-ocr-upgrade", 0L, Collections.singletonList(page));
    }

    public interface ScanCallback {

        void onProgress(
                int completedPages,
                int totalPages
        );

        void onSuccess(
                @NonNull BookOcrResult result
        );

        void onCancelled();

        void onError(
                @NonNull Exception exception
        );
    }

    public static final class BookOcrResult {

        @NonNull
        private final String requestId;

        private final long schoolBookRowId;

        @NonNull
        private final List<PageOcrText> pages;

        private BookOcrResult(
                @NonNull String requestId,
                long schoolBookRowId,
                @NonNull List<PageOcrText> pages
        ) {
            this.requestId = requestId;
            this.schoolBookRowId = schoolBookRowId;
            this.pages =
                    Collections.unmodifiableList(
                            new ArrayList<>(pages)
                    );
        }

        @NonNull
        public String getRequestId() {
            return requestId;
        }

        public long getSchoolBookRowId() {
            return schoolBookRowId;
        }

        @NonNull
        public List<PageOcrText> getPages() {
            return pages;
        }

        public int getPageCount() {
            return pages.size();
        }

        public int getPagesWithTextCount() {
            int count = 0;

            for (PageOcrText page : pages) {
                if (!page.getCombinedText().isEmpty()) {
                    count++;
                }
            }

            return count;
        }
    }

    public static final class PageOcrText {

        private final int pageNumber;

        @NonNull
        private final String pageImagePath;

        @NonNull
        private final String latinText;

        @NonNull
        private final String devanagariText;

        @NonNull
        private final String combinedText;

        private PageOcrText(
                int pageNumber,
                @NonNull String pageImagePath,
                @NonNull String latinText,
                @NonNull String devanagariText,
                @NonNull String combinedText
        ) {
            this.pageNumber = pageNumber;
            this.pageImagePath = pageImagePath;
            this.latinText = latinText;
            this.devanagariText = devanagariText;
            this.combinedText = combinedText;
        }

        public int getPageNumber() {
            return pageNumber;
        }

        @NonNull
        public String getPageImagePath() {
            return pageImagePath;
        }

        @NonNull
        public String getLatinText() {
            return latinText;
        }

        @NonNull
        public String getDevanagariText() {
            return devanagariText;
        }

        @NonNull
        public String getCombinedText() {
            return combinedText;
        }
    }
}
