package com.tridev.studysaathi.overlay;

import com.tridev.studysaathi.photo.StudyPhotoContract;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.ResultReceiver;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.os.BundleCompat;


/**
 * Transparent camera/gallery bridge for the floating Study Saathi overlay.
 *
 * The floating panel remains alive behind this activity; after the user picks
 * or captures a question image, only the Uri is returned to the overlay
 * service. The full Study Saathi activity stack is never opened.
 */
public final class OverlayPhotoInputActivity extends ComponentActivity {

    static final String EXTRA_DOCUMENT_MODE = "overlay_document_mode";
    static final String EXTRA_CAMERA_MODE = "overlay_camera_mode";
    static final String RESULT_URI = "overlay_attachment_uri";
    static final String RESULT_RELEASE_DOCUMENT = "overlay_release_document";
    private boolean resultSent;
    private final ActivityResultLauncher<Boolean> photoLauncher =
            registerForActivityResult(new StudyPhotoContract(), this::handleGalleryResult);

    private final ActivityResultLauncher<String[]> documentLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) deliverDocument(uri);
                else finish();
            });

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (savedInstanceState != null) return;
        try {
            if (getIntent().getBooleanExtra(EXTRA_DOCUMENT_MODE, false)) {
                documentLauncher.launch(new String[]{"text/plain", "application/pdf",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"});
            } else {
                photoLauncher.launch(getIntent().getBooleanExtra(EXTRA_CAMERA_MODE, false));
            }
        } catch (RuntimeException error) {
            android.util.Log.w("StudyPhotoFlow", "Floating AI input could not start", error);
            android.widget.Toast.makeText(this, "अटैचमेंट चुनने का विकल्प अभी उपलब्ध नहीं है।",
                    android.widget.Toast.LENGTH_LONG).show();
            finish();
        }
    }

    private void handleGalleryResult(@Nullable Uri imageUri) {
        if (imageUri == null) {
            finish();
            return;
        }

        deliverAttachment(imageUri);
    }

    private void deliverDocument(Uri uri) {
        boolean releaseAfterRead = false;
        try {
            boolean alreadyPersisted = getContentResolver().getPersistedUriPermissions().stream()
                    .anyMatch(permission -> uri.equals(permission.getUri()) && permission.isReadPermission());
            if (!alreadyPersisted) {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                releaseAfterRead = true;
            }
        } catch (SecurityException error) {
            android.util.Log.w("StudyPhotoFlow", "Document provider did not offer a persistent grant", error);
        }
        if (!sendResult(uri, releaseAfterRead) && releaseAfterRead) {
            getContentResolver().releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
        finish();
    }

    private void deliverAttachment(@NonNull Uri imageUri) {
        sendResult(imageUri, false);
        finish();
    }

    private boolean sendResult(@Nullable Uri uri, boolean releaseAfterRead) {
        if (resultSent) return false;
        resultSent = true;
        Bundle extras = getIntent().getExtras();
        if (extras == null) return false;
        ResultReceiver receiver = BundleCompat.getParcelable(extras,
                StudyOverlayBubbleService.EXTRA_ATTACHMENT_RESULT, ResultReceiver.class);
        if (receiver == null) return false;
        Bundle result = new Bundle();
        result.putParcelable(RESULT_URI, uri);
        result.putBoolean(RESULT_RELEASE_DOCUMENT, releaseAfterRead);
        receiver.send(uri == null ? RESULT_CANCELED : RESULT_OK, result);
        return true;
    }

    @Override public void finish() {
        sendResult(null, false);
        super.finish();
    }

    @Override protected void onDestroy() {
        if (isFinishing()) sendResult(null, false);
        super.onDestroy();
    }
}
