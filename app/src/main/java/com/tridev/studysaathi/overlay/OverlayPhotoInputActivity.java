package com.tridev.studysaathi.overlay;

import com.tridev.studysaathi.photo.StudyPhotoContract;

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


/**
 * Transparent camera/gallery bridge for the floating Study Saathi overlay.
 *
 * The floating panel remains alive behind this activity; after the user picks
 * or captures a question image, only the Uri is returned to the overlay
 * service. The full Study Saathi activity stack is never opened.
 */
public final class OverlayPhotoInputActivity extends ComponentActivity {

    static final String EXTRA_DOCUMENT_MODE = "overlay_document_mode";
    private boolean attachmentDelivered;
    private final ActivityResultLauncher<Boolean> photoLauncher =
            registerForActivityResult(new StudyPhotoContract(), this::handleGalleryResult);

    private final ActivityResultLauncher<String[]> documentLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) deliverAttachment(uri, true);
                else finish();
            });

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (savedInstanceState != null) return;
        if (getIntent().getBooleanExtra(EXTRA_DOCUMENT_MODE, false)) {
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
        photoLauncher.launch(StudyPhotoContract.GALLERY);
    }

    private void launchCamera() {
        photoLauncher.launch(StudyPhotoContract.CAMERA);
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
            attachmentDelivered = true;
        } catch (RuntimeException ignored) {
            // The overlay service may have been stopped while the picker was open.
        }

        finish();
    }
    @Override protected void onDestroy() {
        if (isFinishing() && !attachmentDelivered) {
            Intent cancel = new Intent(this, StudyOverlayBubbleService.class)
                    .setAction(StudyOverlayBubbleService.ACTION_ATTACHMENT_CLOSED)
                    .putExtra(StudyOverlayBubbleService.EXTRA_ATTACHMENT_TOKEN,
                            getIntent().getIntExtra(StudyOverlayBubbleService.EXTRA_ATTACHMENT_TOKEN, -1));
            try {
                ContextCompat.startForegroundService(this, cancel);
            } catch (RuntimeException ignored) {
                // The overlay may have been closed while the picker was open.
            }
        }
        super.onDestroy();
    }

}
