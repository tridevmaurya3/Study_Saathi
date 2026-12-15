package com.tridev.studysaathi;

import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.activity.result.contract.ActivityResultContracts;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tridev.studysaathi.view.StudyWhiteboardView;
import java.io.OutputStream;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;

import com.google.android.material.snackbar.Snackbar;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import com.tridev.studysaathi.databinding.ActivityWhiteboardBinding;
import com.tridev.studysaathi.data.learning.WhiteboardMathEvaluator;

import java.io.File;
import java.io.FileOutputStream;

/** Smart handwriting whiteboard: dual OCR preview plus verified Study Saathi solving. */
public final class WhiteboardActivity extends AppCompatActivity {
    private ActivityWhiteboardBinding binding;
    private TextRecognizer latinRecognizer;
    private TextRecognizer devanagariRecognizer;
    private boolean recognitionRunning;
    private boolean recognitionQueued;
    private boolean autoRecognitionEnabled = true;
    private final androidx.activity.result.ActivityResultLauncher<String> exportBoard =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("image/png"), uri -> {
                if (uri == null) return;
                Bitmap image = binding.studyWhiteboard.createBitmap(true);
                new Thread(() -> {
                    boolean saved = false;
                    try (OutputStream output = getContentResolver().openOutputStream(uri)) {
                        saved = output != null && image.compress(Bitmap.CompressFormat.PNG, 100, output);
                    } catch (java.io.IOException | RuntimeException ignored) {
                        // A provider may deny, close, or run out of storage while writing.
                    } finally {
                        image.recycle();
                    }
                    boolean success = saved;
                    runOnUiThread(() -> {
                        if (!isDestroyed()) Snackbar.make(binding.getRoot(),
                                success ? "Whiteboard saved" : "Could not save the whiteboard",
                                Snackbar.LENGTH_SHORT).show();
                    });
                }, "whiteboard-png").start();
            });
    @NonNull private String lastDetectedText = "";
    private final Handler handwritingHandler = new Handler(Looper.getMainLooper());
    private final Runnable autoRecognize = () -> recognizeBoard(false);

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityWhiteboardBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        latinRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        devanagariRecognizer = TextRecognition.getClient(
                new DevanagariTextRecognizerOptions.Builder().build());

        binding.buttonBack.setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        binding.buttonPen.setOnClickListener(v -> selectTool(StudyWhiteboardView.Tool.PEN));
        binding.buttonEraser.setOnClickListener(v -> selectTool(StudyWhiteboardView.Tool.ERASER));
        binding.buttonUndo.setOnClickListener(v -> binding.studyWhiteboard.undo());
        binding.buttonRedo.setOnClickListener(v -> binding.studyWhiteboard.redo());
        binding.buttonClear.setOnClickListener(v -> new MaterialAlertDialogBuilder(this)
                .setTitle("Clear whiteboard?")
                .setMessage("You can undo this action.")
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Clear", (dialog, which) -> binding.studyWhiteboard.clearBoard())
                .show());
        binding.buttonBoardTools.setOnClickListener(this::showBoardTools);
        binding.buttonRecognize.setOnClickListener(v -> recognizeBoard(false));
        binding.buttonSolve.setOnClickListener(v -> solveWithStudySaathi());
        binding.studyWhiteboard.setOnBoardChanged(this::onBoardChanged);
        updateHistoryButtons();
    }

    private void selectTool(StudyWhiteboardView.Tool tool) {
        binding.studyWhiteboard.setTool(tool);
        String[] labels = {"Pen", "Eraser", "Straight line", "Rectangle", "Ellipse"};
        binding.textWhiteboardMode.setText(labels[tool.ordinal()]);
    }

    private void showBoardTools(View anchor) {
        androidx.appcompat.widget.PopupMenu menu = new androidx.appcompat.widget.PopupMenu(this, anchor);
        for (StudyWhiteboardView.Tool tool : new StudyWhiteboardView.Tool[]{
                StudyWhiteboardView.Tool.LINE, StudyWhiteboardView.Tool.RECTANGLE, StudyWhiteboardView.Tool.OVAL}) {
            String name = tool == StudyWhiteboardView.Tool.LINE ? "Straight line"
                    : tool == StudyWhiteboardView.Tool.RECTANGLE ? "Rectangle" : "Ellipse";
            menu.getMenu().add(name).setOnMenuItemClickListener(item -> {
                selectTool(tool);
                return true;
            });
        }
        menu.getMenu().add("Pen colour").setOnMenuItemClickListener(item -> {
            String[] labels = {"Navy", "Black", "Blue", "Green", "Red"};
            int[] colours = {0xff1f3660, 0xff161616, 0xff2455b8, 0xff237349, 0xffaa3037};
            new MaterialAlertDialogBuilder(this).setTitle("Pen colour")
                    .setItems(labels, (dialog, which) -> {
                        binding.studyWhiteboard.setPenColor(colours[which]);
                        if (binding.studyWhiteboard.getTool() == StudyWhiteboardView.Tool.ERASER) {
                            selectTool(StudyWhiteboardView.Tool.PEN);
                        }
                    }).show();
            return true;
        });
        menu.getMenu().add("Stroke thickness").setOnMenuItemClickListener(item -> {
            int[] widths = {2, 4, 7};
            new MaterialAlertDialogBuilder(this).setTitle("Stroke thickness")
                    .setItems(new String[]{"Thin", "Medium", "Thick"}, (dialog, which) ->
                            binding.studyWhiteboard.setPenWidth(widths[which])).show();
            return true;
        });
        menu.getMenu().add(binding.studyWhiteboard.usesGrid() ? "Hide grid" : "Show grid")
                .setOnMenuItemClickListener(item -> {
                    binding.studyWhiteboard.setGrid(!binding.studyWhiteboard.usesGrid());
                    return true;
                });
        menu.getMenu().add(autoRecognitionEnabled ? "Turn off auto recognition" : "Turn on auto recognition")
                .setOnMenuItemClickListener(item -> {
                    autoRecognitionEnabled = !autoRecognitionEnabled;
                    onBoardChanged();
                    return true;
                });
        menu.getMenu().add("Save as PNG").setEnabled(!binding.studyWhiteboard.isBlank())
                .setOnMenuItemClickListener(item -> {
                    exportBoard.launch("study-saathi-whiteboard.png");
                    return true;
                });
        menu.show();
    }

    private void updateHistoryButtons() {
        binding.buttonUndo.setEnabled(binding.studyWhiteboard.canUndo());
        binding.buttonRedo.setEnabled(binding.studyWhiteboard.canRedo());
        binding.buttonClear.setEnabled(!binding.studyWhiteboard.isBlank());
    }

    private void onBoardChanged() {
        handwritingHandler.removeCallbacks(autoRecognize);
        recognitionQueued = false;
        lastDetectedText = "";
        binding.textWhiteboardCanvasAnswer.setVisibility(View.GONE);
        boolean blank = binding.studyWhiteboard.isBlank();
        binding.textRecognitionStatus.setText(blank ? "Write or draw on the whiteboard"
                : autoRecognitionEnabled ? "Auto recognition ready" : "Tap Recognize to read handwriting");
        updateHistoryButtons();
        if (!blank && autoRecognitionEnabled) handwritingHandler.postDelayed(autoRecognize, 950L);
    }

    private void recognizeBoard(boolean solveAfter) {
        if (recognitionRunning) {
            recognitionQueued = true;
            return;
        }
        if (binding.studyWhiteboard.isDrawing()) return;
        if (binding.studyWhiteboard.isBlank()) {
            Snackbar.make(binding.getRoot(), "पहले whiteboard पर सवाल लिखें।", Snackbar.LENGTH_SHORT).show();
            return;
        }
        recognitionRunning = true;
        setBusy(true, "Latin + Devanagari handwriting पढ़ी जा रही है…");
        int revision = binding.studyWhiteboard.getRevision();
        Bitmap bitmap = binding.studyWhiteboard.createBitmap();
        InputImage image = InputImage.fromBitmap(bitmap, 0);
        latinRecognizer.process(image)
                .addOnSuccessListener(latin -> recognizeDevanagari(
                        image, safe(latin.getText()), bitmap, solveAfter, revision))
                .addOnFailureListener(error -> recognizeDevanagari(
                        image, "", bitmap, solveAfter, revision))
                .addOnCanceledListener(() -> finishRecognition("", bitmap, false, revision));
    }

    private void recognizeDevanagari(InputImage image, String latinText,
                                     Bitmap bitmap, boolean solveAfter, int revision) {
        if (!isCurrentBoard(revision)) {
            finishRecognition("", bitmap, false, revision);
            return;
        }
        devanagariRecognizer.process(image)
                .addOnSuccessListener(devanagari -> finishRecognition(
                        chooseBestText(latinText, devanagari.getText()), bitmap, solveAfter, revision))
                .addOnFailureListener(error -> finishRecognition(latinText, bitmap, solveAfter, revision))
                .addOnCanceledListener(() -> finishRecognition("", bitmap, false, revision));
    }

    private void finishRecognition(String detected, Bitmap bitmap, boolean solveAfter, int revision) {
        recognitionRunning = false;
        if (!isCurrentBoard(revision)) {
            bitmap.recycle();
            if (!isDestroyed() && !isFinishing()) {
                setBusy(false, binding.textRecognitionStatus.getText().toString());
                if (recognitionQueued && autoRecognitionEnabled && !binding.studyWhiteboard.isBlank()) {
                    handwritingHandler.removeCallbacks(autoRecognize);
                    handwritingHandler.postDelayed(autoRecognize, 250L);
                }
            }
            recognitionQueued = false;
            return;
        }
        recognitionQueued = false;
        lastDetectedText = detected;
        String quickAnswer = WhiteboardMathEvaluator.evaluate(detected);
        setBusy(false, detected.isEmpty()
                ? "Handwriting साफ नहीं पढ़ी गई। थोड़ा बड़ा और स्पष्ट लिखकर फिर कोशिश करें।"
                : quickAnswer.isEmpty()
                ? "OCR preview • Text जाँचें और जरूरत हो तो edit करें।"
                : "Smart Calculator: " + detected + " = " + quickAnswer
                        + " • Step explanation के लिए Solve with AI दबाएँ।");
        if (!quickAnswer.isEmpty()) {
            binding.textWhiteboardCanvasAnswer.setText(detected + "  =  " + quickAnswer);
            binding.textWhiteboardCanvasAnswer.setVisibility(View.VISIBLE);
        } else if (!detected.isEmpty()) {
            binding.textWhiteboardCanvasAnswer.setText(
                    "पहचाना: " + detected + "\n✦ से smart answer खोलें");
            binding.textWhiteboardCanvasAnswer.setVisibility(View.VISIBLE);
        }
        if (solveAfter && !detected.isEmpty()) openTutor(bitmap, detected);
        else bitmap.recycle();
    }

    private boolean isCurrentBoard(int revision) {
        return !isFinishing() && !isDestroyed() && !binding.studyWhiteboard.isDrawing()
                && binding.studyWhiteboard.getRevision() == revision;
    }

    private void solveWithStudySaathi() {
        if (binding.studyWhiteboard.isDrawing()) return;
        if (binding.studyWhiteboard.isBlank()) {
            Snackbar.make(binding.getRoot(), "पहले whiteboard पर सवाल लिखें।", Snackbar.LENGTH_SHORT).show();
            return;
        }
        if (lastDetectedText.isEmpty()) {
            recognizeBoard(true);
            return;
        }
        openTutor(binding.studyWhiteboard.createBitmap(), lastDetectedText);
    }

    private void openTutor(@NonNull Bitmap bitmap, @NonNull String detectedText) {
        try {
            File directory = new File(getCacheDir(), "book_cover_cache/question_images");
            if (!directory.exists() && !directory.mkdirs()) throw new IllegalStateException("Image folder unavailable");
            File file = File.createTempFile("whiteboard_", ".png", directory);
            try (FileOutputStream output = new FileOutputStream(file)) {
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
                    throw new IllegalStateException("Whiteboard image could not be saved");
            }
            bitmap.recycle();
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", file);
            Intent intent = new Intent(this, AskStudySaathiActivity.class);
            intent.putExtra(AskStudySaathiActivity.EXTRA_PREFILL_QUESTION,
                    "Whiteboard पर लिखा प्रश्न: " + detectedText
                            + "\nOriginal handwriting image attached है। Subject और intent पहचानकर answer verify करें। "
                            + "Maths हो तो calculation step-by-step दिखाएँ; अन्य subject हो तो class-level explanation दें।");
            intent.putExtra(AskStudySaathiActivity.EXTRA_PREFILL_IMAGE_URI, uri.toString());
            intent.putExtra(AskStudySaathiActivity.EXTRA_PREFILL_IMAGE_PRIVATE_PATH, file.getAbsolutePath());
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);
        } catch (Exception error) {
            if (!bitmap.isRecycled()) bitmap.recycle();
            Snackbar.make(binding.getRoot(), "Whiteboard question तैयार नहीं हो सका। दोबारा कोशिश करें।",
                    Snackbar.LENGTH_LONG).show();
        }
    }

    private void setBusy(boolean busy, String message) {
        binding.progressWhiteboardRecognition.setVisibility(busy ? View.VISIBLE : View.GONE);
        binding.buttonRecognize.setEnabled(!busy);
        binding.buttonSolve.setEnabled(!busy);
        binding.textRecognitionStatus.setText(message);
    }

    private static String chooseBestText(String latin, String devanagari) {
        String first = safe(latin), second = safe(devanagari);
        if (first.isEmpty()) return second;
        if (second.isEmpty()) return first;
        boolean secondHasDevanagari = second.matches("(?s).*[\\u0900-\\u097F].*");
        boolean firstHasDevanagari = first.matches("(?s).*[\\u0900-\\u097F].*");
        if (secondHasDevanagari && !firstHasDevanagari) return second;
        return second.length() > first.length() ? second : first;
    }

    private static String safe(String text) {
        return text == null ? "" : text.trim().replaceAll("[\\t ]+", " ");
    }

    @Override protected void onDestroy() {
        handwritingHandler.removeCallbacksAndMessages(null);
        if (latinRecognizer != null) latinRecognizer.close();
        if (devanagariRecognizer != null) devanagariRecognizer.close();
        super.onDestroy();
    }
}
