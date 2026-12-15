package com.tridev.studysaathi.photo;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import androidx.activity.result.contract.ActivityResultContract;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

public final class StudyPhotoContract extends ActivityResultContract<Boolean, Uri> {
    public static final boolean CAMERA = true;
    public static final boolean GALLERY = false;
    public static final String EXTRA_OVERLAY = "overlay_photo_bridge";

    public enum Storage {
        TEMPORARY(""), BOOK_COVER("book_covers"), CONTENTS("book_contents");

        final String directory;
        Storage(String directory) { this.directory = directory; }
    }

    private final Storage storage;

    public StudyPhotoContract() { this(Storage.TEMPORARY); }

    public StudyPhotoContract(Storage storage) { this.storage = storage; }

    @NonNull @Override
    public Intent createIntent(@NonNull Context context, @NonNull Boolean camera) {
        return new Intent(context, StudyPhotoEditorActivity.class)
                .putExtra(StudyPhotoEditorActivity.CAMERA, camera)
                .putExtra(StudyPhotoEditorActivity.STORAGE, storage.name())
                .putExtra(EXTRA_OVERLAY, context instanceof com.tridev.studysaathi.overlay.OverlayPhotoInputActivity);
    }

    public static Intent edit(Context context, Uri image) {
        return new Intent(context, StudyPhotoEditorActivity.class)
                .setData(image)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }

    @Nullable @Override
    public Uri parseResult(int resultCode, @Nullable Intent data) {
        return resultCode == Activity.RESULT_OK && data != null ? data.getData() : null;
    }
}
