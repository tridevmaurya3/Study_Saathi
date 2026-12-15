package com.tridev.studysaathi.photo;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.slider.Slider;
import com.tridev.studysaathi.R;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class StudyPhotoEditorActivity extends AppCompatActivity {
    static final String CAMERA = "smart_camera";
    static final String STORAGE = "photo_storage";
    private static final int MAX_IMAGE_EDGE = 3200;
    private final ExecutorService images = Executors.newSingleThreadExecutor();
    private Uri source;
    private Uri cameraOutput;
    private Bitmap original;
    private Bitmap display;
    private boolean camera;
    private boolean perspective;
    private boolean saving;
    private int filter;
    private float angle;
    private float[] savedCrop;
    private LinearLayout root;
    private PhotoCropView crop;
    private MaterialButton freeCropButton;
    private MaterialButton perspectiveButton;

    private final ActivityResultLauncher<String[]> gallery = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), this::showImage);
    private final ActivityResultLauncher<Uri> systemCamera = registerForActivityResult(
            new ActivityResultContracts.TakePicture(), captured -> showImage(captured ? cameraOutput : null));
    private final ActivityResultLauncher<IntentSenderRequest> scanner = registerForActivityResult(
            new ActivityResultContracts.StartIntentSenderForResult(), result -> {
                List<Uri> pages = result.getResultCode() == RESULT_OK
                        ? SmartDocumentScanner.pages(result.getData()) : java.util.Collections.emptyList();
                showImage(pages.isEmpty() ? null : pages.get(0));
            });

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        camera = state == null ? getIntent().getBooleanExtra(CAMERA, false) : state.getBoolean(CAMERA);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xfff4f6fa);
        root.setPadding(dp(14), dp(8), dp(14), dp(8));
        setContentView(root);
        if (state != null) {
            String savedSource = state.getString("source");
            source = savedSource == null ? null : Uri.parse(savedSource);
            String savedCameraOutput = state.getString("cameraOutput");
            cameraOutput = savedCameraOutput == null ? null : Uri.parse(savedCameraOutput);
            scannerRequested = state.getBoolean("scannerLaunched");
            angle = state.getFloat("angle");
            filter = state.getInt("filter");
            perspective = state.getBoolean("perspective");
            savedCrop = state.getFloatArray("crop");
            if (source != null) showImage(source);
            else if (camera && !scannerRequested) launchScanner();
        } else if (getIntent().getData() != null) {
            showImage(getIntent().getData());
        } else if (camera) {
            launchScanner();
        } else {
            try {
                gallery.launch(new String[]{"image/*"});
            } catch (RuntimeException error) {
                fail("Gallery is unavailable.");
            }
        }
    }

    private boolean scannerRequested;
    private void launchScanner() {
        if (SmartDocumentScanner.useSystemCamera()) {
            launchSystemCamera();
            return;
        }
        SmartDocumentScanner.open(this, scanner, 1, () -> scannerRequested = true, () ->
                new MaterialAlertDialogBuilder(this)
                        .setMessage(R.string.study_scan_unavailable)
                        .setPositiveButton("Choose Gallery", (dialog, which) -> {
                            camera = false;
                            try {
                                gallery.launch(new String[]{"image/*"});
                            } catch (RuntimeException error) {
                                fail("Gallery is unavailable.");
                            }
                        })
                        .setNegativeButton(android.R.string.cancel, (dialog, which) -> finish())
                        .setOnCancelListener(dialog -> finish()).show());
    }

    private void launchSystemCamera() {
        try {
            File directory = new File(getCacheDir(), "study_photo_editor");
            if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Missing image folder");
            File output = File.createTempFile("capture_", ".jpg", directory);
            cameraOutput = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", output);
            systemCamera.launch(cameraOutput);
            scannerRequested = true;
        } catch (IOException | RuntimeException error) {
            fail(getString(R.string.study_camera_unavailable));
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (source != null) state.putString("source", source.toString());
        if (cameraOutput != null) state.putString("cameraOutput", cameraOutput.toString());
        state.putBoolean("scannerLaunched", scannerRequested);
        state.putBoolean(CAMERA, camera);
        state.putBoolean("perspective", perspective);
        state.putFloat("angle", angle);
        state.putInt("filter", filter);
        state.putFloatArray("crop", crop == null ? savedCrop : crop.selection());
    }

    @Override protected void onDestroy() {
        if (isFinishing() && cameraOutput != null) {
            Uri output = cameraOutput;
            images.execute(() -> getContentResolver().delete(output, null, null));
        }
        images.shutdown();
        super.onDestroy();
    }

    private void showImage(Uri uri) {
        if (uri == null) {
            finish();
            return;
        }
        source = uri;
        root.removeAllViews();
        ProgressBar progress = new ProgressBar(this);
        root.addView(progress, new LinearLayout.LayoutParams(dp(48), dp(48)));
        images.execute(() -> {
            try {
                Bitmap loaded = decode(uri);
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing()) return;
                    original = loaded;
                    buildEditor();
                });
            } catch (IOException | RuntimeException error) {
                runOnUiThread(() -> fail("This photo could not be opened."));
            }
        });
    }

    private void buildEditor() {
        root.removeAllViews();
        TextView title = new TextView(this);
        title.setText(camera ? "Review Capture" : "Edit Image");
        title.setTextColor(0xff162333);
        title.setTextSize(22);
        title.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(title, new LinearLayout.LayoutParams(-1, dp(53)));
        crop = new PhotoCropView(this);
        root.addView(crop, new LinearLayout.LayoutParams(-1, 0, 1));
        updateBitmap();
        if (savedCrop != null) crop.restore(savedCrop, perspective);
        applyFilter();
        LinearLayout tools = row();
        freeCropButton = addButton(tools, "Free Crop", () -> selectPerspective(false));
        addButton(tools, "Auto Edges", this::autoEdges);
        perspectiveButton = addButton(tools, "Perspective", () -> selectPerspective(true));
        showSelectedTool();
        tools = row();
        addButton(tools, "Rotate", () -> {
            angle = (angle + 90) % 360;
            updateBitmap();
        });
        addButton(tools, "Straighten", this::straighten);
        addButton(tools, "Filters", this::chooseFilter);
        LinearLayout actions = row();
        addButton(actions, "Cancel", this::finish);
        String storage = getIntent().getStringExtra(STORAGE);
        int useLabel = R.string.study_use_photo;
        if (StudyPhotoContract.Storage.BOOK_COVER.name().equals(storage)) {
            useLabel = R.string.study_use_cover_photo;
        } else if (StudyPhotoContract.Storage.CONTENTS.name().equals(storage)) {
            useLabel = R.string.study_use_contents_photo;
        }
        MaterialButton useButton = addButton(actions, getString(useLabel), this::save);
        useButton.setBackgroundTintList(ColorStateList.valueOf(0xff2454b9));
        useButton.setTextColor(0xffffffff);
    }

    private void selectPerspective(boolean value) {
        if (saving || perspective == value) return;
        perspective = value;
        crop.setPerspective(value);
        showSelectedTool();
    }

    private void showSelectedTool() {
        styleTool(freeCropButton, !perspective);
        styleTool(perspectiveButton, perspective);
    }

    private void styleTool(MaterialButton button, boolean selected) {
        button.setBackgroundTintList(ColorStateList.valueOf(selected ? 0xff2454b9 : 0xffe6edf7));
        button.setTextColor(selected ? 0xffffffff : 0xff273d65);
        button.setSelected(selected);
    }

    private void straighten() {
        if (saving) return;
        Slider slider = new Slider(this);
        slider.setValueFrom(-15);
        slider.setValueTo(15);
        float base = Math.round(angle / 90) * 90f;
        slider.setValue(Math.max(-15, Math.min(15, angle - base)));
        new MaterialAlertDialogBuilder(this).setTitle("Straighten (degrees)").setView(slider)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Apply", (dialog, which) -> {
                    angle = base + slider.getValue();
                    updateBitmap();
                }).show();
    }

    private void chooseFilter() {
        if (saving) return;
        new MaterialAlertDialogBuilder(this).setTitle("Filters")
                .setSingleChoiceItems(new String[]{"Original", "Grayscale", "Document contrast"},
                        filter, (dialog, which) -> {
                            filter = which;
                            applyFilter();
                            dialog.dismiss();
                        }).show();
    }

    private void applyFilter() {
        crop.setFilter(selectedFilter());
    }

    private ColorMatrixColorFilter selectedFilter() {
        if (filter == 0) return null;
        ColorMatrix matrix = new ColorMatrix();
        matrix.setSaturation(0);
        if (filter == 2) matrix.postConcat(new ColorMatrix(new float[]{
                1.35f,0,0,0,-36, 0,1.35f,0,0,-36, 0,0,1.35f,0,-36, 0,0,0,1,0}));
        return new ColorMatrixColorFilter(matrix);
    }

    private void autoEdges() {
        if (saving) return;
        Bitmap sample = Bitmap.createScaledBitmap(display, 160, 160, true);
        int[] pixels = new int[160 * 160];
        sample.getPixels(pixels, 0, 160, 0, 0, 160, 160);
        if (sample != display) sample.recycle();
        int left = findEdge(pixels, true, false);
        int right = findEdge(pixels, true, true);
        int top = findEdge(pixels, false, false);
        int bottom = findEdge(pixels, false, true);
        crop.setCrop(left / 159f, top / 159f, right / 159f, bottom / 159f);
        if (left == 0 && top == 0 && right == 159 && bottom == 159) {
            Toast.makeText(this, "No clear edges. Adjust the crop corners.", Toast.LENGTH_SHORT).show();
        }
    }

    private static int findEdge(int[] pixels, boolean columns, boolean reverse) {
        int best = reverse ? 159 : 0;
        double bestScore = 17;
        for (int offset = 3; offset <= 42; offset++) {
            int position = reverse ? 159 - offset : offset;
            double score = 0;
            for (int across = 32; across < 128; across++) {
                int before = columns ? across * 160 + position - 2 : (position - 2) * 160 + across;
                int after = columns ? across * 160 + position + 2 : (position + 2) * 160 + across;
                score += Math.min(70, Math.abs(luma(pixels[before]) - luma(pixels[after])));
            }
            score = score / 96 - offset * .12;
            if (score > bestScore) {
                bestScore = score;
                best = position;
            }
        }
        return best;
    }

    private static int luma(int pixel) {
        return ((pixel >> 16 & 255) * 77 + (pixel >> 8 & 255) * 150 + (pixel & 255) * 29) >> 8;
    }

    private void updateBitmap() {
        if (saving) return;
        Bitmap previous = display;
        Matrix rotation = new Matrix();
        rotation.setRotate(angle);
        display = Bitmap.createBitmap(original, 0, 0, original.getWidth(),
                original.getHeight(), rotation, true);
        crop.setPhoto(display);
        if (previous != null && previous != original && previous != display) previous.recycle();
    }

    private void save() {
        if (display == null || saving) return;
        saving = true;
        setEditorEnabled(false);
        final Bitmap output;
        try {
            output = crop.render(perspective, selectedFilter());
        } catch (RuntimeException error) {
            saveError();
            return;
        }
        images.execute(() -> {
            File target = null;
            try {
                String storage = getIntent().getStringExtra(STORAGE);
                StudyPhotoContract.Storage location = storage == null ? StudyPhotoContract.Storage.TEMPORARY
                        : StudyPhotoContract.Storage.valueOf(storage);
                File directory = location == StudyPhotoContract.Storage.TEMPORARY
                        ? new File(getCacheDir(), "study_photo_editor")
                        : new File(getFilesDir(), location.directory);
                if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Missing image folder");
                target = File.createTempFile("photo_", ".jpg", directory);
                try (FileOutputStream stream = new FileOutputStream(target)) {
                    if (!output.compress(Bitmap.CompressFormat.JPEG, 95, stream)) throw new IOException("JPEG export failed");
                }
                Uri result = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", target);
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing()) return;
                    setResult(RESULT_OK, new Intent().setData(result).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                    finish();
                });
            } catch (IOException | RuntimeException error) {
                if (target != null) target.delete();
                runOnUiThread(this::saveError);
            } finally {
                output.recycle();
            }
        });
    }

    private void saveError() {
        if (isDestroyed() || isFinishing()) return;
        saving = false;
        setEditorEnabled(true);
        Toast.makeText(this, "Could not save this photo. Try again.", Toast.LENGTH_LONG).show();
    }

    private void setEditorEnabled(boolean enabled) {
        for (int i = 0; i < root.getChildCount(); i++) {
            if (!(root.getChildAt(i) instanceof LinearLayout)) continue;
            LinearLayout row = (LinearLayout) root.getChildAt(i);
            for (int j = 0; j < row.getChildCount(); j++) row.getChildAt(j).setEnabled(enabled);
        }
        crop.setEnabled(enabled);
    }

    private Bitmap decode(Uri uri) throws IOException {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), uri),
                    (decoder, info, source) -> {
                        int width = info.getSize().getWidth();
                        int height = info.getSize().getHeight();
                        float scale = Math.min(1f, MAX_IMAGE_EDGE / (float) Math.max(width, height));
                        decoder.setTargetSize(Math.max(1, Math.round(width * scale)),
                                Math.max(1, Math.round(height * scale)));
                        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    });
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(input, null, options);
        }
        options.inSampleSize = 1;
        while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > MAX_IMAGE_EDGE) {
            options.inSampleSize *= 2;
        }
        options.inJustDecodeBounds = false;
        Bitmap image;
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            image = BitmapFactory.decodeStream(input, null, options);
        }
        if (image == null) throw new IOException("Invalid photo");
        int orientation;
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            orientation = input == null ? 1 : new ExifInterface(input)
                    .getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
        } catch (IOException ignored) {
            orientation = 1;
        }
        Matrix transform = new Matrix();
        switch (orientation) {
            case 2: transform.setScale(-1, 1); break;
            case 3: transform.setRotate(180); break;
            case 4: transform.setScale(1, -1); break;
            case 5: transform.setRotate(90); transform.postScale(-1, 1); break;
            case 6: transform.setRotate(90); break;
            case 7: transform.setRotate(270); transform.postScale(-1, 1); break;
            case 8: transform.setRotate(270); break;
            default: return image;
        }
        Bitmap corrected = Bitmap.createBitmap(image, 0, 0, image.getWidth(), image.getHeight(), transform, true);
        if (corrected != image) image.recycle();
        return corrected;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return row;
    }

    private MaterialButton addButton(LinearLayout row, String text, Runnable action) {
        MaterialButton button = new MaterialButton(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(13);
        button.setInsetTop(dp(3));
        button.setInsetBottom(dp(3));
        button.setCornerRadius(dp(18));
        button.setPadding(dp(4), 0, dp(4), 0);
        styleTool(button, false);
        button.setOnClickListener(view -> action.run());
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, dp(44), 1);
        size.setMargins(dp(2), 0, dp(2), 0);
        row.addView(button, size);
        return button;
    }

    private int dp(int dp) { return Math.round(dp * getResources().getDisplayMetrics().density); }

    private void fail(String message) {
        if (isDestroyed() || isFinishing()) return;
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        finish();
    }
}
