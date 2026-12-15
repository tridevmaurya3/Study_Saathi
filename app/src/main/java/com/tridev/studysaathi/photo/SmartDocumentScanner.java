package com.tridev.studysaathi.photo;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions;
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning;
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult;
import java.util.ArrayList;
import java.util.List;

public final class SmartDocumentScanner {
    private SmartDocumentScanner() {}

    public static boolean useSystemCamera() {
        // Android 16 devices can get stuck in the Play services scanner review UI.
        return Build.VERSION.SDK_INT >= 36;
    }

    public static void open(Activity activity, ActivityResultLauncher<IntentSenderRequest> launcher,
                            int pageLimit, Runnable onLaunched, Runnable onUnavailable) {
        GmsDocumentScannerOptions options = new GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(false)
                .setPageLimit(pageLimit)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .build();
        try {
            GmsDocumentScanning.getClient(options).getStartScanIntent(activity)
                    .addOnSuccessListener(activity, sender -> {
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        try {
                            launcher.launch(new IntentSenderRequest.Builder(sender).build());
                            onLaunched.run();
                        } catch (RuntimeException error) {
                            onUnavailable.run();
                        }
                    })
                    .addOnFailureListener(activity, error -> onUnavailable.run());
        } catch (RuntimeException error) {
            onUnavailable.run();
        }
    }

    public static List<Uri> pages(Intent data) {
        List<Uri> pages = new ArrayList<>();
        if (data == null) return pages;
        GmsDocumentScanningResult result = GmsDocumentScanningResult.fromActivityResultIntent(data);
        if (result != null && result.getPages() != null) {
            for (GmsDocumentScanningResult.Page page : result.getPages()) {
                pages.add(page.getImageUri());
            }
        }
        return pages;
    }
}
