package com.tridev.studysaathi.overlay;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.IOException;

/**
 * Transparent camera/gallery bridge for the floating Study Saathi overlay.
 *
 * The floating panel remains alive behind this activity; after the user picks
 * or captures a question image, only the Uri is returned to the overlay
 * service. The full Study Saathi activity stack is never opened.
 */
public final class OverlayPhotoInputActivity extends ComponentActivity {

    static final String EXTRA_DOCUMENT_MODE = "overlay_document_mode";
    private static final String CAMERA_URI = "overlay_camera_uri";
    private static final String PHOTO_DIRECTORY =
            "book_cover_cache/overlay_question_images";

    @Nullable
    private Uri pendingCameraUri;

    private final ActivityResultLauncher<String[]> galleryLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.OpenDocument(),
                    this::handleGalleryResult
            );

    private final ActivityResultLauncher<String[]> documentLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) deliverAttachment(uri, true);
                else finish();
            });

    private final ActivityResultLauncher<Uri> cameraLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.TakePicture(),
                    success -> {
                        if (Boolean.TRUE.equals(success)
                                && pendingCameraUri != null) {
                            deliverPhoto(pendingCameraUri);
                        } else {
                            finish();
                        }
                    }
            );

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (savedInstanceState != null) {
            pendingCameraUri = androidx.core.os.BundleCompat.getParcelable(
                    savedInstanceState, CAMERA_URI, Uri.class);
        } else if (getIntent().getBooleanExtra(EXTRA_DOCUMENT_MODE, false)) {
            try {
                documentLauncher.launch(new String[]{"text/plain", "application/pdf",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"});
            } catch (RuntimeException error) {
                finish();
            }
        } else {
            showSourceChooser();
        }
    }

    @Override protected void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putParcelable(CAMERA_URI, pendingCameraUri);
    }

    private void showSourceChooser() {
        new AlertDialog.Builder(this)
                .setTitle("Question photo")
                .setItems(
                        new CharSequence[]{
                                "📷 Camera से photo लें",
                                "🖼 Gallery से चुनें"
                        },
                        (dialog, which) -> {
                            if (which == 0) {
                                launchCamera();
                            } else {
                                launchGallery();
                            }
                        }
                )
                .setOnCancelListener(dialog -> finish())
                .show();
    }

    private void launchGallery() {
        try {
            galleryLauncher.launch(new String[]{"image/*"});
        } catch (RuntimeException error) {
            finish();
        }
    }

    private void launchCamera() {
        try {
            File directory = new File(getCacheDir(), PHOTO_DIRECTORY);
            if (!directory.exists() && !directory.mkdirs()) {
                finish();
                return;
            }

            File imageFile = File.createTempFile(
                    "overlay_question_",
                    ".jpg",
                    directory
            );

            pendingCameraUri = FileProvider.getUriForFile(
                    this,
                    getPackageName() + ".fileprovider",
                    imageFile
            );

            cameraLauncher.launch(pendingCameraUri);
        } catch (IOException | RuntimeException error) {
            finish();
        }
    }

    private void handleGalleryResult(@Nullable Uri imageUri) {
        if (imageUri == null) {
            finish();
            return;
        }

        deliverPhoto(imageUri);
    }

    private void deliverPhoto(@NonNull Uri imageUri) {
        deliverAttachment(imageUri, false);
    }

    private void deliverAttachment(@NonNull Uri uri, boolean document) {
        Intent serviceIntent = new Intent(this, StudyOverlayBubbleService.class)
                .setAction(document ? StudyOverlayBubbleService.ACTION_DOCUMENT_RESULT
                        : StudyOverlayBubbleService.ACTION_PHOTO_RESULT)
                .setData(uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .putExtra(StudyOverlayBubbleService.EXTRA_ATTACHMENT_TOKEN,
                        getIntent().getIntExtra(StudyOverlayBubbleService.EXTRA_ATTACHMENT_TOKEN, -1));

        try {
            ContextCompat.startForegroundService(this, serviceIntent);
        } catch (RuntimeException ignored) {
            // The overlay service may have been stopped while the picker was open.
        }

        finish();
    }
}
