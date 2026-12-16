package com.tridev.studysaathi.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.AtomicFile;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.tridev.studysaathi.R;
import com.tridev.studysaathi.data.local.entity.StudentProfileEntity;
import com.tridev.studysaathi.data.repository.StudentProfileRepository;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class StudyProfilePhoto {
    private static final int PHOTO_SIZE = 192;
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();

    private StudyProfilePhoto() {}

    public static void save(AppCompatActivity activity, long profileId, long createdAt, Uri source) {
        Context context = activity.getApplicationContext();
        File file = photoFile(context, profileId, createdAt);
        WORKER.execute(() -> {
            boolean saved = writePhoto(context, file, source);
            activity.runOnUiThread(() -> {
                if (activity.isDestroyed() || activity.isFinishing()) return;
                if (saved) StudyPageChrome.apply(activity);
                else Toast.makeText(activity, R.string.study_profile_photo_failed, Toast.LENGTH_SHORT).show();
            });
        });
    }

    private static boolean writePhoto(Context context, File file, Uri source) {
        AtomicFile target = new AtomicFile(file);
        FileOutputStream output = null;
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            try (InputStream stream = context.getContentResolver().openInputStream(source)) {
                BitmapFactory.decodeStream(stream, null, options);
            }
            if (options.outWidth < 1 || options.outHeight < 1) return false;
            options.inJustDecodeBounds = false;
            options.inSampleSize = 1;
            while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > PHOTO_SIZE * 2) {
                options.inSampleSize *= 2;
            }
            Bitmap image;
            try (InputStream stream = context.getContentResolver().openInputStream(source)) {
                image = BitmapFactory.decodeStream(stream, null, options);
            }
            if (image == null) return false;
            int side = Math.min(image.getWidth(), image.getHeight());
            Bitmap square = Bitmap.createBitmap(image, (image.getWidth() - side) / 2,
                    (image.getHeight() - side) / 2, side, side);
            Bitmap scaled = Bitmap.createScaledBitmap(square, PHOTO_SIZE, PHOTO_SIZE, true);
            output = target.startWrite();
            if (!scaled.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                target.failWrite(output);
                return false;
            }
            target.finishWrite(output);
            return true;
        } catch (IOException | RuntimeException exception) {
            if (output != null) target.failWrite(output);
            return false;
        }
    }

    private static Object resetAvatar(AppCompatActivity activity, ImageView avatar) {
        Object request = new Object();
        avatar.setTag(request);
        // The profile drawer has its own initial beneath the image.
        boolean initialFallback = avatar.getId() == R.id.imageDrawerProfilePhoto;
        avatar.setVisibility(initialFallback ? android.view.View.INVISIBLE : android.view.View.VISIBLE);
        avatar.setImageResource(R.drawable.ic_study_person);
        avatar.setImageTintList(ColorStateList.valueOf(activity.getColor(R.color.ss_primary)));
        avatar.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int padding = StudyPageChrome.dp(activity, 8);
        avatar.setPadding(padding, padding, padding, padding);
        return request;
    }

    static void refresh(AppCompatActivity activity, ImageView avatar, boolean parent) {
        Object request = resetAvatar(activity, avatar);
        if (parent) return;
        new StudentProfileRepository(activity).getActiveProfile(new StudentProfileRepository.SingleProfileCallback() {
            @Override
            public void onSuccess(StudentProfileEntity profile) {
                if (profile != null && !activity.isFinishing() && !activity.isDestroyed()
                        && avatar.getTag() == request) {
                    loadPhoto(activity, avatar, profile, request);
                }
            }

            @Override
            public void onError(@NonNull Exception exception) {
                // Keep default avatar.
            }
        });
    }

    public static void refreshForProfile(AppCompatActivity activity, ImageView avatar,
                                         StudentProfileEntity profile) {
        Object request = resetAvatar(activity, avatar);
        if (profile != null) loadPhoto(activity, avatar, profile, request);
    }

    private static void loadPhoto(AppCompatActivity activity, ImageView avatar,
                                  StudentProfileEntity profile, Object request) {
        File file = photoFile(activity.getApplicationContext(), profile.getProfileId(), profile.getCreatedAt());
        WORKER.execute(() -> {
            Bitmap image = readPhoto(file);
            if (image == null) return;
            activity.runOnUiThread(() -> {
                if (activity.isDestroyed() || activity.isFinishing() || avatar.getTag() != request) return;
                avatar.setImageTintList(null);
                avatar.setPadding(0, 0, 0, 0);
                avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
                avatar.setImageBitmap(image);
                avatar.setVisibility(android.view.View.VISIBLE);
            });
        });
    }

    private static Bitmap readPhoto(File file) {
        try (InputStream stream = new AtomicFile(file).openRead()) {
            return BitmapFactory.decodeStream(stream);
        } catch (IOException exception) {
            return null;
        }
    }

    private static File photoFile(Context context, long profileId, long createdAt) {
        return new File(context.getNoBackupFilesDir(), "study-avatar-" + profileId + "-" + createdAt + ".png");
    }
}
