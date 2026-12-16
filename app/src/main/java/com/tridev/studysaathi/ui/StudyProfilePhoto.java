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
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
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
        saveFile(activity, file, source, () -> StudyPageChrome.apply(activity));
    }

    public static void saveStudent(AppCompatActivity activity, long id, long createdAt, Uri source, Runnable done) {
        saveFile(activity, photoFile(activity, id, createdAt), source, done);
    }

    public static void saveParent(AppCompatActivity activity, String uid, Uri source, Runnable done) {
        if (!ProfileIdentity.isVerifiedParent(uid)) return;
        saveFile(activity, parentFile(activity, uid), source, done);
    }

    private static void saveFile(AppCompatActivity activity, File file, Uri source, Runnable done) {
        Context context = activity.getApplicationContext();
        WORKER.execute(() -> {
            boolean saved = writePhoto(context, file, source);
            activity.runOnUiThread(() -> {
                if (activity.isDestroyed() || activity.isFinishing()) return;
                if (saved) done.run();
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
        boolean initialFallback = avatar.getId() == R.id.imageDrawerProfilePhoto
                || avatar.getId() == R.id.imageStudentProfilePhoto
                || avatar.getId() == R.id.imageParentStudentPhoto
                || avatar.getId() == R.id.imageSelectedStudentPhoto
                || avatar.getId() == R.id.imageSettingsStudentPhoto
                || avatar.getId() == R.id.identityPhoto;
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
        if (parent) {
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            if (user != null && ProfileIdentity.isVerifiedParent(user.getUid())) {
                showInitial(avatar, user.getDisplayName(), "P");
                loadFile(activity, avatar, parentFile(activity, user.getUid()), request, user.getUid());
            }
            return;
        }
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

    public static void refreshForProfileId(AppCompatActivity activity, ImageView avatar, long id) {
        Object request = resetAvatar(activity, avatar);
        new StudentProfileRepository(activity).getProfileById(id, new StudentProfileRepository.SingleProfileCallback() {
            @Override public void onSuccess(StudentProfileEntity profile) {
                if (profile != null && avatar.getTag() == request && !activity.isFinishing() && !activity.isDestroyed())
                    loadPhoto(activity, avatar, profile, request);
            }
            @Override public void onError(@NonNull Exception e) { }
        });
    }

    private static void loadPhoto(AppCompatActivity activity, ImageView avatar,
                                  StudentProfileEntity profile, Object request) {
        showInitial(avatar, profile.getStudentName(), "S");
        File file = photoFile(activity.getApplicationContext(), profile.getProfileId(), profile.getCreatedAt());
        loadFile(activity, avatar, file, request, null);
    }

    private static void showInitial(ImageView avatar, String name, String fallback) {
        if (avatar.getId() != R.id.study_header_avatar) return;
        String clean = name == null ? "" : name.trim();
        String initial = clean.isEmpty() ? fallback : new String(Character.toChars(clean.codePointAt(0))).toUpperCase(java.util.Locale.ROOT);
        avatar.setImageTintList(null);
        avatar.setPadding(0,0,0,0);
        avatar.setScaleType(ImageView.ScaleType.FIT_CENTER);
        avatar.setImageDrawable(new android.graphics.drawable.Drawable() {
            private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override public void draw(android.graphics.Canvas canvas) {
                android.graphics.Rect b = getBounds();
                paint.setColor(avatar.getContext().getColor(R.color.ss_primary));
                paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                paint.setTextAlign(android.graphics.Paint.Align.CENTER);
                paint.setTextSize(b.height() * 0.48f);
                canvas.drawText(initial, b.exactCenterX(), b.exactCenterY() - (paint.ascent() + paint.descent()) / 2, paint);
            }
            @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
            @Override public void setColorFilter(android.graphics.ColorFilter filter) { paint.setColorFilter(filter); }
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
            @Override public int getIntrinsicWidth() { return 40; }
            @Override public int getIntrinsicHeight() { return 40; }
        });
    }

    private static void loadFile(AppCompatActivity activity, ImageView avatar, File file, Object request, String parentUid) {
        WORKER.execute(() -> {
            Bitmap image = readPhoto(file);
            if (image == null) return;
            activity.runOnUiThread(() -> {
                if (activity.isDestroyed() || activity.isFinishing() || avatar.getTag() != request
                        || (parentUid != null && !ProfileIdentity.isVerifiedParent(parentUid))) return;
                avatar.setImageTintList(null);
                avatar.setPadding(0, 0, 0, 0);
                avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
                avatar.setImageBitmap(image);
                avatar.setVisibility(android.view.View.VISIBLE);
            });
        });
    }

    public static void refreshParent(AppCompatActivity activity, ImageView avatar) {
        refresh(activity, avatar, true);
    }

    public static void remove(AppCompatActivity activity, String parentUid, long id, long createdAt, Runnable done) {
        if (parentUid != null && !ProfileIdentity.isVerifiedParent(parentUid)) return;
        File file = parentUid != null ? parentFile(activity, parentUid) : photoFile(activity, id, createdAt);
        WORKER.execute(() -> {
            new AtomicFile(file).delete();
            activity.runOnUiThread(() -> { if (!activity.isFinishing() && !activity.isDestroyed()) done.run(); });
        });
    }

    private static File parentFile(Context context, String uid) {
        return new File(context.getNoBackupFilesDir(), "parent-avatar-" + Uri.encode(uid) + ".png");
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
