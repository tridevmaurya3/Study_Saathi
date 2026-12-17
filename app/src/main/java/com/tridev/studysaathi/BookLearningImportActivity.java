package com.tridev.studysaathi;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.graphics.drawable.GradientDrawable;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.net.Uri;
import androidx.activity.result.IntentSenderRequest;
import com.tridev.studysaathi.data.content.storage.ScanDraftStore;
import com.tridev.studysaathi.photo.SmartDocumentScanner;
import com.tridev.studysaathi.photo.StudyPhotoContract;
import android.os.Bundle;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tridev.studysaathi.data.content.importer
        .BookDocumentPageExtractor;
import com.tridev.studysaathi.data.content.importer
        .BookLearningSourcePicker;
import com.tridev.studysaathi.data.content.model
        .BookLearningImportRequest;
import com.tridev.studysaathi.data.content.parser
        .BookChapterBoundaryDetector;
import com.tridev.studysaathi.data.content.parser
        .BookChapterSectionExtractor;
import com.tridev.studysaathi.data.content.scanner
        .BookPageOcrScanner;
import com.tridev.studysaathi.data.local.entity
        .SchoolBookChapterEntity;
import com.tridev.studysaathi.data.repository
        .BookExtractedContentSaveCoordinator;
import com.tridev.studysaathi.data.repository
        .BookChapterPageImportCoordinator;
import com.tridev.studysaathi.data.repository
        .SchoolBookChapterRepository;
import com.tridev.studysaathi.databinding
        .ActivityBookLearningImportBinding;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Parent द्वारा full-book PDF/image चुनने की entry screen.
 */
public final class BookLearningImportActivity
        extends AppCompatActivity {

    public static final String EXTRA_BOOK_ROW_ID =
            "extra_book_row_id";

    public static final String EXTRA_BOOK_TITLE =
            "extra_book_title";

    private static final long INVALID_BOOK_ROW_ID =
            0L;

    private ActivityBookLearningImportBinding binding;

    private long bookRowId =
            INVALID_BOOK_ROW_ID;

    @NonNull
    private String bookTitle = "";

    @Nullable
    private BookLearningImportRequest importRequest;

    private BookDocumentPageExtractor pageExtractor;

    private BookPageOcrScanner pageOcrScanner;

    private BookExtractedContentSaveCoordinator
            extractedContentSaveCoordinator;

    private BookChapterPageImportCoordinator
            pageImportCoordinator;

    private SchoolBookChapterRepository
            chapterRepository;

    @Nullable
    private BookPageOcrScanner.BookOcrResult
            latestOcrResult;

    @Nullable
    private BookChapterBoundaryDetector.DetectionResult
            latestBoundaryResult;

    @NonNull
    private final ArrayList<BookChapterBoundaryReviewActivity
            .ApprovedChapterBoundary> approvedBoundaries =
            new ArrayList<>();

    @NonNull
    private final ArrayList<BookChapterSectionExtractor
            .ExtractedChapterContent> extractedChapterContents =
            new ArrayList<>();

    private boolean extractingPages;
    private boolean openingScanner;
    private boolean savingScan;
    private long targetChapterId;
    private long replacementPageId;
    private long reviewChapterId;
    private String reviewChapterTitle;
    private String targetChapterTitle;
    private ScanDraftStore scanDraftStore;
    private static final ExecutorService SCAN_STORAGE = Executors.newSingleThreadExecutor();
    private List<File> savedScanFiles = java.util.Collections.emptyList();
    private final ArrayList<Uri> scannedPages = new ArrayList<>();

    private final ActivityResultLauncher<Intent> imageEditor =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                Intent data = result.getData();
                if (result.getResultCode() == Activity.RESULT_OK && data != null && data.getData() != null) {
                    handleSelectedSource(data.getData(), true);
                }
            });

    private final ActivityResultLauncher<IntentSenderRequest> documentScannerLauncher =
            registerForActivityResult(new ActivityResultContracts.StartIntentSenderForResult(), result -> {
                openingScanner = false;
                if (!canUpdateScreen()) return;
                setSelectionControlsEnabled(true);
                if (result.getResultCode() != Activity.RESULT_OK) return;
                List<Uri> pageUris = SmartDocumentScanner.pages(result.getData());
                if (pageUris.isEmpty()) {
                    showMessage(getString(R.string.study_scan_empty));
                    return;
                }
                updateScanDraft(() -> {
                    List<ScanDraftStore.PageSource> sources = new ArrayList<>();
                    for (Uri page : pageUris) {
                        sources.add(() -> getContentResolver().openInputStream(page));
                    }
                    return scanDraftStore.append(sources);
                }, true);
            });

    private void openDocumentScanner() {
        if (openingScanner || extractingPages || savingScan) return;
        int remaining = ScanDraftStore.MAX_PAGES - savedScanFiles.size();
        if (remaining <= 0) {
            showMessage(getString(R.string.study_scan_limit));
            return;
        }
        openingScanner = true;
        setSelectionControlsEnabled(false);
        SmartDocumentScanner.open(this, documentScannerLauncher,
                Math.min(ScanDraftStore.BATCH_SIZE, remaining), () -> {}, () -> {
                    openingScanner = false;
                    if (!canUpdateScreen()) return;
                    setSelectionControlsEnabled(true);
                    showMessage(getString(R.string.study_scan_unavailable));
                });
    }

    private interface ScanDraftOperation {
        List<File> run() throws IOException;
    }

    private void updateScanDraft(ScanDraftOperation operation, boolean selectDraft) {
        savingScan = true;
        setSelectionControlsEnabled(false);
        SCAN_STORAGE.execute(() -> {
            try {
                List<File> files = operation.run();
                runOnUiThread(() -> finishScanDraftUpdate(files, selectDraft, null));
            } catch (IOException | RuntimeException error) {
                List<File> files = scanDraftStore.pages();
                runOnUiThread(() -> finishScanDraftUpdate(files, selectDraft, error));
            }
        });
    }

    private void finishScanDraftUpdate(List<File> files, boolean selectDraft, Exception error) {
        if (!canUpdateScreen()) return;
        savingScan = false;
        savedScanFiles = files;
        if (selectDraft) useSavedScan();
        updateScanDraftControls();
        showDraftThumbnails(files);
        setSelectionControlsEnabled(true);
        if (error != null) showMessage(readableMessage(error, "Scan draft could not be saved."));
    }

    private void useSavedScan() {
        latestOcrResult = null;
        latestBoundaryResult = null;
        draftsReadyForReview = false;
        resetImportPreview();
        scannedPages.clear();
        for (File page : savedScanFiles) scannedPages.add(Uri.fromFile(page));
        if (scannedPages.isEmpty()) {
            importRequest = null;
            showEmptySelection();
            return;
        }
        importRequest = BookLearningImportRequest.create(bookRowId, scannedPages.get(0).toString(),
                getString(R.string.study_scan_document) + ".jpg", "image/jpeg", 0L);
        showSelectedSource(importRequest);
        binding.selectedBookLearningSourceDetailsTextView.setText(
                getString(R.string.study_scan_page_count, scannedPages.size()));
        binding.startBookLearningImportButton.setText(targetChapterId > 0 ? getString(R.string.study_scan_read_review)
                        : getString(R.string.study_scan_process, scannedPages.size()));
    }

    private void updateScanDraftControls() {
        int count = savedScanFiles.size();
        binding.scanBookLearningSourceButton.setText(count == 0
                ? R.string.study_smart_camera : R.string.study_scan_continue);
        binding.bookScanDraftCard.setVisibility(count == 0 ? View.GONE : View.VISIBLE);
        binding.bookScanDraftStatus.setVisibility(count == 0 ? View.GONE : View.VISIBLE);
        if (count > 0) {
            binding.bookScanDraftStatus.setText(count == ScanDraftStore.MAX_PAGES
                    ? getString(R.string.study_scan_limit)
                    : getString(R.string.study_scan_resume, count, count + 1));
            long total = 0;
            for (File file : savedScanFiles) total += file.length();
            binding.bookScanDraftStatus.append("\nScanned: " + com.tridev.studysaathi.ui.ScanPageUi.size(total) + " · Digital: Pending");
        }
        binding.discardBookScanDraft.setVisibility(count == 0 ? View.GONE : View.VISIBLE);
        binding.useBookScanDraft.setVisibility(count > 0 && scannedPages.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private int draftThumbnailStart;
    private static final int DRAFT_THUMBNAILS_PER_GROUP = 4;

    private void showDraftThumbnails(List<File> files) {
        LinearLayout thumbnails = binding.bookScanDraftThumbnails;
        thumbnails.removeAllViews();
        thumbnails.setVisibility(files.isEmpty() ? View.GONE : View.VISIBLE);
        binding.bookScanDraftNavigation.setVisibility(
                files.size() > DRAFT_THUMBNAILS_PER_GROUP ? View.VISIBLE : View.GONE);
        if (files.isEmpty()) {
            draftThumbnailStart = 0;
            return;
        }

        List<ImageView> images = new ArrayList<>();
        int lastGroupStart = ((files.size() - 1) / DRAFT_THUMBNAILS_PER_GROUP) * DRAFT_THUMBNAILS_PER_GROUP;
        draftThumbnailStart = Math.max(0, Math.min(draftThumbnailStart, lastGroupStart));
        int start = draftThumbnailStart;
        int end = Math.min(start + DRAFT_THUMBNAILS_PER_GROUP, files.size());
        binding.bookScanDraftPrevious.setVisibility(start > 0 ? View.VISIBLE : View.INVISIBLE);
        binding.bookScanDraftNext.setVisibility(end < files.size() ? View.VISIBLE : View.INVISIBLE);
        int height = draftDp(76);
        for (int i = start; i < end; i++) {
            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);
            ImageView page = new ImageView(this);
            page.setScaleType(ImageView.ScaleType.FIT_CENTER);
            FrameLayout preview = new FrameLayout(this);
            preview.addView(page, new FrameLayout.LayoutParams(draftDp(64), height, Gravity.CENTER));
            TextView remove = new TextView(this);
            remove.setText("×");
            remove.setTextSize(19);
            int errorColor = com.google.android.material.color.MaterialColors.getColor(
                    remove, com.google.android.material.R.attr.colorError, 0xffb52e32);
            remove.setTextColor(errorColor);
            remove.setGravity(Gravity.CENTER);
            remove.setContentDescription(getString(R.string.study_scan_delete_page, i + 1));
            remove.setFocusable(true);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(com.google.android.material.color.MaterialColors.getColor(
                    remove, com.google.android.material.R.attr.colorSurface, 0xffffffff));
            circle.setStroke(draftDp(1), errorColor);
            remove.setBackground(circle);
            FrameLayout.LayoutParams cut = new FrameLayout.LayoutParams(
                    draftDp(23), draftDp(23), Gravity.TOP | Gravity.END);
            cut.setMarginEnd(0);
            preview.addView(remove, cut);
            File file = files.get(i);
            int pageNumber = i + 1;
            remove.setOnClickListener(view -> confirmDeleteDraftPage(file, pageNumber));
            tile.addView(preview, new LinearLayout.LayoutParams(draftDp(64), height));
            TextView label = new TextView(this);
            label.setText(getString(R.string.study_scan_draft_page_label, i + 1)
                    + "\n" + com.tridev.studysaathi.ui.ScanPageUi.size(file.length()));
            List<Uri> previewUris = new ArrayList<>();
            for (File source : files) previewUris.add(Uri.fromFile(source));
            int previewIndex = i;
            page.setOnClickListener(view -> com.tridev.studysaathi.ui.ScanPageUi.show(this, previewUris, previewIndex));
            page.setContentDescription("Page " + pageNumber + " · Open full screen");
            label.setGravity(Gravity.CENTER);
            tile.addView(label, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams tileParams = new LinearLayout.LayoutParams(0, -2, 1f);
            thumbnails.addView(tile, tileParams);
            images.add(page);
        }
        SCAN_STORAGE.execute(() -> {
            List<Bitmap> bitmaps = new ArrayList<>();
            for (int i = start; i < end; i++) {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(files.get(i).getPath(), options);
                options.inSampleSize = 1;
                while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > height * 2) {
                    options.inSampleSize *= 2;
                }
                options.inJustDecodeBounds = false;
                bitmaps.add(BitmapFactory.decodeFile(files.get(i).getPath(), options));
            }
            runOnUiThread(() -> {
                if (!canUpdateScreen() || savedScanFiles != files || draftThumbnailStart != start) {
                    for (Bitmap bitmap : bitmaps) if (bitmap != null) bitmap.recycle();
                    return;
                }
                for (int i = 0; i < images.size(); i++) images.get(i).setImageBitmap(bitmaps.get(i));
            });
        });
    }

    private int draftDp(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    private void confirmDeleteDraftPage(File file, int pageNumber) {
        if (savingScan || openingScanner || extractingPages) return;
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.study_scan_delete_page, pageNumber) + "?")
                .setMessage(R.string.study_scan_delete_page_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.study_scan_delete, (confirmation, which) -> {
                    if (!savingScan && !openingScanner && !extractingPages) {
                        updateScanDraft(() -> scanDraftStore.removePage(file), !scannedPages.isEmpty());
                    }
                }).show();
        dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setTextColor(
                com.google.android.material.color.MaterialColors.getColor(binding.getRoot(),
                        com.google.android.material.R.attr.colorError, 0xffb52e32));
    }

    private void discardScanDraft() {
        List<File> snapshot = savedScanFiles;
        new MaterialAlertDialogBuilder(this).setMessage(R.string.study_scan_discard_prompt)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.study_scan_discard, (dialog, which) ->
                        updateScanDraft(() -> scanDraftStore.clearIfUnchanged(snapshot), !scannedPages.isEmpty()))
                .show();
    }

    private boolean draftsReadyForReview;

    @NonNull
    private final ActivityResultLauncher<Intent>
            sourcePickerLauncher =
            registerForActivityResult(
                    new ActivityResultContracts
                            .StartActivityForResult(),
                    result -> {
                        if (result.getResultCode()
                                != Activity.RESULT_OK) {
                            return;
                        }

                        Intent resultData =
                                result.getData();

                        Uri sourceUri =
                                resultData == null
                                        ? null
                                        : resultData.getData();

                        if (sourceUri == null) {
                            showMessage(
                                    "Selected book file "
                                            + "could not be read."
                            );
                            return;
                        }

                        try {
                            if (BookLearningSourcePicker.isPdf(this, sourceUri)) {
                                handleSelectedSource(sourceUri, false);
                            } else {
                                imageEditor.launch(StudyPhotoContract.edit(this, sourceUri));
                            }
                        } catch (IOException | RuntimeException error) {
                            showMessage(readableMessage(error, "The selected file could not be opened."));
                        }
                    }
            );

    @NonNull
    private final ActivityResultLauncher<Intent>
            boundaryReviewLauncher =
            registerForActivityResult(
                    new ActivityResultContracts
                            .StartActivityForResult(),
                    result ->
                            handleBoundaryReviewResult(
                                    result.getResultCode(),
                                    result.getData()
                            )
            );

    @NonNull
    public static Intent createIntent(
            @NonNull Context context,
            long bookRowId,
            @Nullable String bookTitle
    ) {
        Intent intent =
                new Intent(
                        context,
                        BookLearningImportActivity.class
                );

        intent.putExtra(
                EXTRA_BOOK_ROW_ID,
                bookRowId
        );

        intent.putExtra(
                EXTRA_BOOK_TITLE,
                safeText(bookTitle)
        );

        return intent;
    }

    public static Intent createChapterIntent(Context context, long bookRowId,
                                             SchoolBookChapterEntity chapter) {
        return createIntent(context, bookRowId, chapter.getDisplayTitle())
                .putExtra("target_chapter_id", chapter.getChapterRowId())
                .putExtra("target_chapter_title", chapter.getDisplayTitle());
    }

    @Override
    protected void onCreate(
            @Nullable Bundle savedInstanceState
    ) {
        super.onCreate(savedInstanceState);

        binding =
                ActivityBookLearningImportBinding.inflate(
                        getLayoutInflater()
                );

        setContentView(
                binding.getRoot()
        );

        pageExtractor =
                new BookDocumentPageExtractor(
                        this
                );

        pageOcrScanner =
                new BookPageOcrScanner();

        extractedContentSaveCoordinator =
                new BookExtractedContentSaveCoordinator(
                        this
                );

        pageImportCoordinator =
                new BookChapterPageImportCoordinator(
                        this
                );

        chapterRepository =
                new SchoolBookChapterRepository(
                        this
                );

        readArguments();

        if (bookRowId <= INVALID_BOOK_ROW_ID) {
            showMessage(
                    "Exact book details are missing."
            );
            finish();
            return;
        }

        targetChapterId = Math.max(0L, getIntent().getLongExtra("target_chapter_id", 0L));
        replacementPageId = Math.max(0L, getIntent().getLongExtra("replacement_page_id", 0L));
        targetChapterTitle = safeText(getIntent().getStringExtra("target_chapter_title"));
        scanDraftStore = new ScanDraftStore(replacementPageId > 0
                ? new File(getNoBackupFilesDir(), "replace_page_" + replacementPageId) : getNoBackupFilesDir(),
                bookRowId, targetChapterId);
        setupToolbar();
        setupClickListeners();
        showEmptySelection();
        showBookTitle();
        if (targetChapterId > 0) {
            binding.bookLearningImportToolbar.setTitle(R.string.study_scan_chapter);
            binding.bookLearningImportTitleTextView.setVisibility(View.VISIBLE);
            binding.bookLearningImportSubtitleTextView.setVisibility(View.VISIBLE);
            binding.bookLearningImportTitleTextView.setText(targetChapterTitle);
            binding.bookLearningImportSubtitleTextView.setText(R.string.study_scan_chapter_subtitle);
            binding.bookLearningSafetyCard.setVisibility(View.GONE);
            binding.bookLearningSourceStep.setVisibility(View.GONE);
        }
        updateScanDraft(scanDraftStore::pages, importRequest == null);
    }

    @Override
    protected void onDestroy() {
        if (pageExtractor != null) {
            pageExtractor.close();
        }

        if (pageOcrScanner != null) {
            pageOcrScanner.close();
        }

        if (pageImportCoordinator != null) {
            pageImportCoordinator.close();
        }

        super.onDestroy();
    }

    private void readArguments() {
        bookRowId =
                getIntent().getLongExtra(
                        EXTRA_BOOK_ROW_ID,
                        INVALID_BOOK_ROW_ID
                );

        bookTitle =
                safeText(
                        getIntent().getStringExtra(
                                EXTRA_BOOK_TITLE
                        )
                );
    }

    private void setupToolbar() {
        binding.bookLearningImportToolbar
                .setNavigationOnClickListener(
                        ignored -> finish()
                );
    }

    private void setupClickListeners() {
        binding.scanBookLearningSourceButton.setOnClickListener(view -> openDocumentScanner());
        binding.discardBookScanDraft.setOnClickListener(view -> discardScanDraft());
        binding.bookScanDraftPrevious.setOnClickListener(view -> {
            draftThumbnailStart -= DRAFT_THUMBNAILS_PER_GROUP;
            showDraftThumbnails(savedScanFiles);
        });
        binding.bookScanDraftNext.setOnClickListener(view -> {
            draftThumbnailStart += DRAFT_THUMBNAILS_PER_GROUP;
            showDraftThumbnails(savedScanFiles);
        });
        binding.useBookScanDraft.setOnClickListener(view -> {
            useSavedScan();
            updateScanDraftControls();
        });
        binding.assignBookScanToChapter.setOnClickListener(view -> assignCurrentScanToChapter());
        binding.chooseBookLearningSourceButton
                .setOnClickListener(
                        ignored ->
                                sourcePickerLauncher.launch(
                                        BookLearningSourcePicker
                                                .createPickerIntent()
                                )
                );

        binding.startBookLearningImportButton
                .setOnClickListener(
                        ignored -> {
                            if (draftsReadyForReview) {
                                openSavedChaptersForReview();
                                return;
                            }

                            if (latestBoundaryResult != null
                                    && latestBoundaryResult
                                    .isSuccessful()) {
                                openBoundaryReview();
                                return;
                            }

                            if (latestOcrResult != null && !latestOcrResult.getPages().isEmpty()) {
                                assignCurrentScanToChapter();
                                return;
                            }
                            prepareChapterDetection();
                        }
                );

        binding.cancelBookLearningImportButton
                .setOnClickListener(
                        ignored -> finish()
                );
    }

    private void showBookTitle() {
        if (bookTitle.isEmpty()) {
            return;
        }

        binding.bookLearningImportToolbar
                .setSubtitle(bookTitle);
    }

    private void resetImportPreview() {
        latestOcrResult = null;
        reviewChapterId = 0;
        binding.assignBookScanToChapter.setVisibility(View.GONE);
        latestBoundaryResult = null;
        draftsReadyForReview = false;
        approvedBoundaries.clear();
        extractedChapterContents.clear();
    }

    private void handleSelectedSource(@NonNull Uri sourceUri, boolean editedImage) {
        scannedPages.clear();
        updateScanDraftControls();
        resetImportPreview();
        setSelectionControlsEnabled(false);

        try {
            importRequest = editedImage
                    ? BookLearningSourcePicker.createEditedImageRequest(this, bookRowId, sourceUri)
                    : BookLearningSourcePicker.createImportRequest(this, bookRowId, sourceUri);

            showSelectedSource(
                    importRequest
            );
        } catch (IOException
                 | IllegalArgumentException exception) {
            importRequest = null;
            showEmptySelection();
            showMessage(
                    readableMessage(
                            exception,
                            "Please select a readable "
                                    + "PDF or image file."
                    )
            );
        } finally {
            setSelectionControlsEnabled(true);
        }
    }

    private void showSelectedSource(
            @NonNull BookLearningImportRequest request
    ) {
        binding.selectedBookLearningSourceCard
                .setVisibility(View.VISIBLE);

        binding.noBookLearningSourceTextView
                .setVisibility(View.GONE);

        binding.selectedBookLearningSourceNameTextView
                .setText(
                        request.getDisplayName()
                );

        binding.selectedBookLearningSourceDetailsTextView
                .setText(
                        createSourceDetails(request)
                );

        binding.bookLearningImportProgressCard
                .setVisibility(View.GONE);

        binding.startBookLearningImportButton
                .setText(
                        targetChapterId > 0 ? getString(R.string.study_scan_read_review)
                                : "Continue to Chapter Review"
                );

        binding.startBookLearningImportButton
                .setEnabled(true);
    }

    private void showEmptySelection() {
        binding.selectedBookLearningSourceCard
                .setVisibility(View.GONE);

        binding.noBookLearningSourceTextView
                .setVisibility(View.VISIBLE);

        binding.bookLearningImportProgressCard
                .setVisibility(View.GONE);

        binding.startBookLearningImportButton
                .setEnabled(false);
    }

    private void prepareChapterDetection() {
        BookLearningImportRequest request =
                importRequest;

        if (request == null || extractingPages || savingScan || openingScanner) {
            showMessage(
                    "पहले PDF या image book file चुनें।"
            );
            return;
        }

        request.markReadingDocument();
        extractingPages = true;

        binding.bookLearningImportProgressCard
                .setVisibility(View.VISIBLE);

        binding.bookLearningImportProgressTitleTextView
                .setText("Preparing book pages");

        binding.bookLearningImportProgressMessageTextView
                .setText(
                        "PDF/image पढ़ी जा रही है…"
                );

        binding.bookLearningImportProgressIndicator
                .setIndeterminate(true);

        setSelectionControlsEnabled(false);

        pageExtractor.extractPages(
                request,
                new ArrayList<>(scannedPages),
                new BookDocumentPageExtractor
                        .ExtractionCallback() {

                    @Override
                    public void onProgress(
                            int completedPages,
                            int totalPages
                    ) {
                        if (!canUpdateScreen()) {
                            return;
                        }

                        binding.bookLearningImportProgressIndicator
                                .setIndeterminate(false);

                        binding.bookLearningImportProgressIndicator
                                .setMax(
                                        Math.max(
                                                1,
                                                totalPages
                                        )
                                );

                        binding.bookLearningImportProgressIndicator
                                .setProgressCompat(
                                        completedPages,
                                        true
                                );

                        binding.bookLearningImportProgressMessageTextView
                                .setText(
                                        completedPages
                                                + " / "
                                                + totalPages
                                                + " pages prepared"
                                );
                    }

                    @Override
                    public void onSuccess(
                            @NonNull BookDocumentPageExtractor
                                    .ExtractionResult result
                    ) {
                        if (!canUpdateScreen()) {
                            return;
                        }

                        request.markDetectingChapters();
                        startBookPageOcr(
                                request,
                                result
                        );
                    }

                    @Override
                    public void onCancelled() {
                        if (!canUpdateScreen()) {
                            return;
                        }

                        extractingPages = false;
                        setSelectionControlsEnabled(true);

                        binding.bookLearningImportProgressTitleTextView
                                .setText(
                                        "Page preparation cancelled"
                                );
                    }

                    @Override
                    public void onError(
                            @NonNull Exception exception
                    ) {
                        if (!canUpdateScreen()) {
                            return;
                        }

                        extractingPages = false;
                        setSelectionControlsEnabled(true);

                        binding.bookLearningImportProgressTitleTextView
                                .setText(
                                        "Book pages could not be prepared"
                                );

                        binding.bookLearningImportProgressMessageTextView
                                .setText(
                                        readableMessage(
                                                exception,
                                                "Please choose the book "
                                                        + "file again."
                                        )
                                );

                        showMessage(
                                readableMessage(
                                        exception,
                                        "Book page extraction failed."
                                )
                        );
                    }
                }
        );
    }

    private void startBookPageOcr(
            @NonNull BookLearningImportRequest request,
            @NonNull BookDocumentPageExtractor
                    .ExtractionResult extractionResult
    ) {
        latestOcrResult = null;
        latestBoundaryResult = null;

        binding.bookLearningImportProgressTitleTextView
                .setText(
                        "Reading book text"
                );

        binding.bookLearningImportProgressMessageTextView
                .setText(
                        "OCR 0 / "
                                + extractionResult.getPageCount()
                                + " pages"
                );

        binding.bookLearningImportProgressIndicator
                .setIndeterminate(false);

        binding.bookLearningImportProgressIndicator
                .setMax(
                        Math.max(
                                1,
                                extractionResult.getPageCount()
                        )
                );

        binding.bookLearningImportProgressIndicator
                .setProgressCompat(
                        0,
                        false
                );

        pageOcrScanner.scanPages(
                extractionResult,
                new BookPageOcrScanner.ScanCallback() {

                    @Override
                    public void onProgress(
                            int completedPages,
                            int totalPages
                    ) {
                        if (!canUpdateScreen()) {
                            return;
                        }

                        binding.bookLearningImportProgressIndicator
                                .setMax(
                                        Math.max(
                                                1,
                                                totalPages
                                        )
                                );

                        binding.bookLearningImportProgressIndicator
                                .setProgressCompat(
                                        completedPages,
                                        true
                                );

                        binding.bookLearningImportProgressMessageTextView
                                .setText(
                                        "OCR "
                                                + completedPages
                                                + " / "
                                                + totalPages
                                                + " pages"
                                );
                    }

                    @Override
                    public void onSuccess(
                            @NonNull BookPageOcrScanner
                                    .BookOcrResult result
                    ) {
                        if (!canUpdateScreen()) {
                            return;
                        }

                        latestOcrResult = result;
                        extractingPages = false;
                        setSelectionControlsEnabled(true);
                        binding.assignBookScanToChapter.setVisibility(View.VISIBLE);
                        binding.assignBookScanToChapter.setText("Assign to Page / Chapter");
                        binding.startBookLearningImportButton.setText("Choose Page / Chapter");
                        binding.bookLearningImportProgressTitleTextView.setText("OCR complete");
                        binding.bookLearningImportProgressMessageTextView.setText(
                                result.getPages().size() + " pages ready to assign");
                        long scannedBytes = 0, digitalBytes = 0;
                        for (BookPageOcrScanner.PageOcrText page : result.getPages()) {
                            scannedBytes += Math.max(0, com.tridev.studysaathi.ui.ScanPageUi.bytes(BookLearningImportActivity.this, com.tridev.studysaathi.ui.ScanPageUi.uri(page.getPageImagePath())));
                            digitalBytes += com.tridev.studysaathi.data.content.storage.MaterialStorageSummary.textBytes(page.getCombinedText());
                        }
                        binding.bookLearningImportProgressMessageTextView.append("\nScanned: "
                                + com.tridev.studysaathi.ui.ScanPageUi.size(scannedBytes) + " · Digital: " + com.tridev.studysaathi.ui.ScanPageUi.size(digitalBytes));
                        if (!result.getPages().isEmpty()) assignCurrentScanToChapter();
                        else showMessage("No readable pages. Your scan draft is safe.");
                    }

                    @Override
                    public void onCancelled() {
                        if (!canUpdateScreen()) {
                            return;
                        }

                        extractingPages = false;
                        setSelectionControlsEnabled(true);

                        binding.bookLearningImportProgressTitleTextView
                                .setText(
                                        "Book OCR cancelled"
                                );
                    }

                    @Override
                    public void onError(
                            @NonNull Exception exception
                    ) {
                        if (!canUpdateScreen()) {
                            return;
                        }

                        extractingPages = false;
                        request.markFailed(
                                readableMessage(
                                        exception,
                                        "Book OCR failed."
                                )
                        );

                        setSelectionControlsEnabled(true);

                        binding.bookLearningImportProgressTitleTextView
                                .setText(
                                        "Book text could not be read"
                                );

                        binding.bookLearningImportProgressMessageTextView
                                .setText(
                                        readableMessage(
                                                exception,
                                                "Please try another "
                                                        + "clear PDF/image."
                                        )
                                );

                        showMessage(
                                readableMessage(
                                        exception,
                                        "Book OCR failed."
                                )
                        );
                    }
                }
        );
    }

    private void detectChapterBoundaries(
            @NonNull BookPageOcrScanner.BookOcrResult
                    ocrResult
    ) {
        binding.bookLearningImportProgressTitleTextView
                .setText(
                        "Detecting chapter boundaries"
                );

        binding.bookLearningImportProgressMessageTextView
                .setText(
                        "Chapter headings और page ranges "
                                + "पहचाने जा रहे हैं…"
                );

        BookChapterBoundaryDetector.DetectionResult
                detectionResult =
                BookChapterBoundaryDetector.detect(
                        ocrResult
                );

        latestBoundaryResult = detectionResult;
        extractingPages = false;
        setSelectionControlsEnabled(true);

        binding.startBookLearningImportButton
                .setEnabled(false);

        if (!detectionResult.isSuccessful()) {
            binding.bookLearningImportProgressTitleTextView
                    .setText(
                            "Using existing chapter ranges"
                    );

            binding.bookLearningImportProgressMessageTextView
                    .setText(
                            "OCR heading स्पष्ट नहीं है। "
                                    + "Parent द्वारा पहले से तय "
                                    + "chapters लोड किए जा रहे हैं…"
                    );

            loadExistingChapterBoundaryFallback(
                    ocrResult,
                    detectionResult.getErrorMessage()
            );
            return;
        }

        int detectedChapterCount =
                detectionResult
                        .getChapterCandidates()
                        .size();

        int carefulReviewCount = 0;

        for (BookChapterBoundaryDetector
                .ChapterBoundaryCandidate candidate
                : detectionResult
                .getChapterCandidates()) {

            if (candidate.requiresCarefulReview()) {
                carefulReviewCount++;
            }
        }

        binding.bookLearningImportProgressTitleTextView
                .setText(
                        "Chapter boundaries detected"
                );

        binding.bookLearningImportProgressMessageTextView
                .setText(
                        detectedChapterCount
                                + " chapters मिले। "
                                + carefulReviewCount
                                + " chapters को careful Parent "
                                + "review चाहिए। अगले चरण में "
                                + "पूरी list edit/approve होगी।"
                );

        binding.startBookLearningImportButton
                .setText(
                        "Review Detected Chapters"
                );

        binding.startBookLearningImportButton
                .setEnabled(true);

        showMessage(
                detectedChapterCount
                        + " chapter boundaries मिलीं।"
        );

        openBoundaryReview();
    }

    private void loadExistingChapterBoundaryFallback(
            @NonNull BookPageOcrScanner.BookOcrResult
                    ocrResult,
            @NonNull String originalDetectionError
    ) {
        chapterRepository.getChaptersForBook(
                bookRowId,
                new SchoolBookChapterRepository
                        .ChaptersCallback() {

                    @Override
                    public void onSuccess(
                            @NonNull List<SchoolBookChapterEntity>
                                    chapters
                    ) {
                        if (!canUpdateScreen()) {
                            return;
                        }

                        BookChapterBoundaryDetector
                                .DetectionResult fallbackResult =
                                BookChapterBoundaryDetector
                                        .fromExistingChapters(
                                                ocrResult.getRequestId(),
                                                bookRowId,
                                                ocrResult.getPageCount(),
                                                chapters
                                        );

                        if (!fallbackResult.isSuccessful()) {
                            showBoundaryFallbackFailure(
                                    originalDetectionError,
                                    fallbackResult
                                            .getErrorMessage()
                            );
                            return;
                        }

                        latestBoundaryResult =
                                fallbackResult;

                        showTrustedExistingBoundaries(
                                fallbackResult
                        );
                    }

                    @Override
                    public void onError(
                            @NonNull Exception exception
                    ) {
                        if (!canUpdateScreen()) {
                            return;
                        }

                        showBoundaryFallbackFailure(
                                originalDetectionError,
                                readableMessage(
                                        exception,
                                        "Existing chapters "
                                                + "could not be loaded."
                                )
                        );
                    }
                }
        );
    }

    private void showTrustedExistingBoundaries(
            @NonNull BookChapterBoundaryDetector
                    .DetectionResult detectionResult
    ) {
        int chapterCount =
                detectionResult
                        .getChapterCandidates()
                        .size();

        extractingPages = false;
        setSelectionControlsEnabled(true);

        binding.bookLearningImportProgressTitleTextView
                .setText(
                        "Existing chapter ranges loaded"
                );

        binding.bookLearningImportProgressMessageTextView
                .setText(
                        chapterCount
                                + " Parent-defined chapters मिले। "
                                + "OCR heading की जगह इन्हीं trusted "
                                + "page ranges का उपयोग होगा।"
                );

        binding.startBookLearningImportButton
                .setText(
                        "Review Existing Chapters"
                );

        binding.startBookLearningImportButton
                .setEnabled(true);

        showMessage(
                chapterCount
                        + " trusted chapter ranges loaded."
        );

        openBoundaryReview();
    }

    private void showBoundaryFallbackFailure(
            @NonNull String originalError,
            @NonNull String fallbackError
    ) {
        latestBoundaryResult = null;
        extractingPages = false;
        setSelectionControlsEnabled(true);

        binding.bookLearningImportProgressTitleTextView
                .setText(
                        "Chapter ranges need correction"
                );

        binding.bookLearningImportProgressMessageTextView
                .setText(
                        originalError
                                + "\n"
                                + fallbackError
                );

        binding.startBookLearningImportButton
                .setText(
                        "No Valid Chapter Ranges"
                );

        binding.startBookLearningImportButton
                .setEnabled(false);

        showMessage(
                "Existing chapter page ranges जाँचें।"
        );
    }

    private void openBoundaryReview() {
        BookChapterBoundaryDetector.DetectionResult
                detectionResult =
                latestBoundaryResult;

        if (detectionResult == null
                || !detectionResult.isSuccessful()) {
            showMessage(
                    "No detected chapter list is available."
            );
            return;
        }

        Intent intent =
                BookChapterBoundaryReviewActivity
                        .createIntent(
                                this,
                                detectionResult,
                                bookTitle
                        );

        if (latestOcrResult != null) {
            ArrayList<String> paths = new ArrayList<>();
            ArrayList<String> sizes = new ArrayList<>();
            for (BookPageOcrScanner.PageOcrText page : latestOcrResult.getPages()) {
                paths.add(page.getPageImagePath());
                sizes.add(com.tridev.studysaathi.data.content.storage.MaterialStorageSummary.textBytes(page.getCombinedText()) + "");
            }
            intent.putStringArrayListExtra("scan_preview_paths", paths);
            intent.putStringArrayListExtra("scan_digital_bytes", sizes);
        }
        try {
            boundaryReviewLauncher.launch(intent);
        } catch (RuntimeException exception) {
            showMessage(
                    readableMessage(
                            exception,
                            "Chapter review screen "
                                    + "could not be opened."
                    )
            );
        }
    }

    @SuppressWarnings("deprecation")
    private void handleBoundaryReviewResult(
            int resultCode,
            @Nullable Intent resultData
    ) {
        if (resultCode != Activity.RESULT_OK
                || resultData == null) {

            if (latestBoundaryResult != null
                    && latestBoundaryResult
                    .isSuccessful()) {
                binding.startBookLearningImportButton
                        .setText(
                                "Review Detected Chapters"
                        );
                binding.startBookLearningImportButton
                        .setEnabled(true);
            }

            return;
        }

        Serializable serializable =
                resultData.getSerializableExtra(
                        BookChapterBoundaryReviewActivity
                                .EXTRA_APPROVED_BOUNDARIES
                );

        if (!(serializable instanceof ArrayList<?>)) {
            showMessage(
                    "Approved chapter ranges could not be read."
            );
            return;
        }

        ArrayList<?> rawList =
                (ArrayList<?>) serializable;

        approvedBoundaries.clear();

        for (Object item : rawList) {
            if (item instanceof
                    BookChapterBoundaryReviewActivity
                            .ApprovedChapterBoundary) {

                approvedBoundaries.add(
                        (BookChapterBoundaryReviewActivity
                                .ApprovedChapterBoundary) item
                );
            }
        }

        if (approvedBoundaries.isEmpty()) {
            showMessage(
                    "At least one approved chapter is required."
            );
            return;
        }

        BookLearningImportRequest request =
                importRequest;

        if (request != null) {
            request.markExtractingContent();
        }

        importPageWiseChapterDrafts();
    }

    private boolean canAssign(BookPageOcrScanner.BookOcrResult result) {
        return canUpdateScreen() && result == latestOcrResult && !extractingPages && !draftsReadyForReview;
    }

    private void assignCurrentScanToChapter() {
        BookPageOcrScanner.BookOcrResult result = latestOcrResult;
        if (result == null || result.getPages().isEmpty() || !canAssign(result)) return;
        if (replacementPageId > 0) {
            if (result.getPages().size() != 1) { showMessage("Remove extra scans; replace requires exactly one page."); return; }
            chapterRepository.getChapterByRowId(targetChapterId, new SchoolBookChapterRepository.SingleChapterCallback() {
                @Override public void onSuccess(@Nullable SchoolBookChapterEntity chapter) {
                    if (chapter == null || !canAssign(result)) return;
                    LinearLayout body = com.tridev.studysaathi.ui.ScanDialogs.body(BookLearningImportActivity.this);
                    com.tridev.studysaathi.ui.ScanDialogs.heading(body, "Replace saved page?", chapter.getDisplayTitle());
                    body.addView(com.tridev.studysaathi.ui.ScanDialogs.label(BookLearningImportActivity.this,
                            "The selected page will be replaced only after the new scan is safely processed. Parent approval is required again.", 14, false));
                    androidx.appcompat.app.AlertDialog dialog = com.tridev.studysaathi.ui.ScanDialogs.create(BookLearningImportActivity.this, body);
                    com.google.android.material.button.MaterialButton replace = com.tridev.studysaathi.ui.ScanDialogs.button(BookLearningImportActivity.this, "Replace for review", true);
                    com.google.android.material.button.MaterialButton cancel = com.tridev.studysaathi.ui.ScanDialogs.button(BookLearningImportActivity.this, "Cancel", false);
                    body.addView(replace); body.addView(cancel);
                    cancel.setOnClickListener(v -> dialog.dismiss());
                    replace.setOnClickListener(v -> {
                        dialog.dismiss();
                        if (canAssign(result)) saveToExactChapter(result, chapter, replacementPageId, true, true);
                    });
                    com.tridev.studysaathi.ui.ScanDialogs.show(dialog, BookLearningImportActivity.this);
                }
                @Override public void onError(@NonNull Exception error) { if (canUpdateScreen()) showMessage("Could not load selected chapter."); }
            });
            return;
        }
        LinearLayout body = com.tridev.studysaathi.ui.ScanDialogs.body(this);
        com.tridev.studysaathi.ui.ScanDialogs.heading(body, "Add scanned pages to", result.getPages().size() + " pages ready to assign");
        androidx.appcompat.app.AlertDialog dialog = com.tridev.studysaathi.ui.ScanDialogs.create(this, body);
        String[] titles = {"Existing page", "Existing chapter", "New chapter", "Detect book chapter ranges", "View original scanned pages"};
        String[] subtitles = {"Insert before / after", "Add more pages", "Create and add pages", "Find chapters in scanned pages", "Preview before assigning"};
        for (int i = 0; i < titles.length; i++) {
            final int choice = i;
            com.tridev.studysaathi.ui.ScanDialogs.choice(body, titles[i], subtitles[i], () -> {
                dialog.dismiss();
                if (!canAssign(result)) return;
                if (choice == 2) createScanChapter(result);
                else if (choice == 3) { reviewChapterId = 0; detectChapterBoundaries(result); }
                else if (choice == 4) {
                    List<Uri> originals = new ArrayList<>();
                    for (BookPageOcrScanner.PageOcrText page : result.getPages())
                        originals.add(com.tridev.studysaathi.ui.ScanPageUi.uri(page.getPageImagePath()));
                    com.tridev.studysaathi.ui.ScanPageUi.show(this, originals, 0);
                } else selectScanChapter(result, choice == 0);
            });
        }
        com.google.android.material.button.MaterialButton cancel = com.tridev.studysaathi.ui.ScanDialogs.button(this, "Cancel", false);
        body.addView(cancel, new LinearLayout.LayoutParams(-1, -2));
        cancel.setOnClickListener(v -> dialog.dismiss());
        com.tridev.studysaathi.ui.ScanDialogs.show(dialog, this);
    }

    private void selectScanChapter(BookPageOcrScanner.BookOcrResult result, boolean insert) {
        chapterRepository.getChaptersForBook(bookRowId, new SchoolBookChapterRepository.ChaptersCallback() {
            @Override public void onSuccess(@NonNull List<SchoolBookChapterEntity> chapters) {
                if (!canAssign(result)) return;
                if (chapters.isEmpty()) { showMessage("No chapter exists. Create a new chapter."); return; }
                showScanChapterPicker(result, insert, chapters);
            }
            @Override public void onError(@NonNull Exception error) { if (canUpdateScreen()) showMessage(readableMessage(error, "Cannot load chapters.")); }
        });
    }

    private void showScanChapterPicker(BookPageOcrScanner.BookOcrResult result, boolean insert,
            List<SchoolBookChapterEntity> chapters) {
        java.util.function.Consumer<String> open = subject -> {
            if (!canAssign(result)) return;
            com.tridev.studysaathi.ui.ScanChapterDialogs.select(this, chapters, targetChapterId, subject, chapter -> {
                if (!canAssign(result)) return;
                if (insert) choosePagePosition(result, chapter);
                else confirmScanDestination(result, chapter, -1L, true);
            });
        };
        // Resolve the subject from the exact book, rather than assuming Sanskrit or using the chapter title.
        new com.tridev.studysaathi.data.repository.SchoolBookRepository(this).getBookByRowId(bookRowId,
                new com.tridev.studysaathi.data.repository.SchoolBookRepository.SingleBookCallback() {
                    @Override public void onSuccess(@Nullable com.tridev.studysaathi.data.local.entity.SchoolBookEntity book) {
                        if (!canAssign(result)) return;
                        if (book == null || book.getSubjectRowId() <= 0) { open.accept(""); return; }
                        new com.tridev.studysaathi.data.repository.SchoolSubjectRepository(BookLearningImportActivity.this)
                                .getSubjectByRowId(book.getSubjectRowId(),
                                        new com.tridev.studysaathi.data.repository.SchoolSubjectRepository.SingleSubjectCallback() {
                                            @Override public void onSuccess(@Nullable com.tridev.studysaathi.data.local.entity.SchoolSubjectEntity subject) {
                                                if (subject == null) { open.accept(""); return; }
                                                String name = subject.getDisplayName(false);
                                                open.accept(name.isEmpty() ? subject.getDisplayName(true) : name);
                                            }
                                            @Override public void onError(@NonNull Exception error) { open.accept(""); }
                                        });
                    }
                    @Override public void onError(@NonNull Exception error) { open.accept(""); }
                });
    }

    private void choosePagePosition(BookPageOcrScanner.BookOcrResult result, SchoolBookChapterEntity chapter) {
        new com.tridev.studysaathi.data.repository.SchoolBookChapterPageRepository(this)
                .getPagesForChapter(chapter.getChapterRowId(), new com.tridev.studysaathi.data.repository.SchoolBookChapterPageRepository.PagesCallback() {
                    @Override public void onSuccess(@NonNull List<com.tridev.studysaathi.data.local.entity.SchoolBookChapterPageEntity> pages) {
                        if (!canAssign(result)) return;
                        if (pages.isEmpty()) { confirmScanDestination(result, chapter, -1L, true); return; }
                        String[] labels = new String[pages.size()];
                        for (int i = 0; i < pages.size(); i++) labels[i] = "Page " + pages.get(i).getPageOrder()
                                + " · " + pages.get(i).getPageTitle();
                        new MaterialAlertDialogBuilder(BookLearningImportActivity.this).setTitle("Choose existing page")
                                .setItems(labels, (dialog, index) -> {
                                    long anchor = pages.get(index).getChapterPageRowId();
                                    new MaterialAlertDialogBuilder(BookLearningImportActivity.this)
                                            .setTitle("Insert scanned pages")
                                            .setItems(new String[]{"Before selected page", "After selected page"},
                                                    (d, position) -> confirmScanDestination(result, chapter, anchor, position == 1))
                                            .setNegativeButton(android.R.string.cancel, null).show();
                                }).setNegativeButton(android.R.string.cancel, null).show();
                    }
                    @Override public void onError(@NonNull Exception error) { if (canUpdateScreen()) showMessage(readableMessage(error, "Cannot load pages.")); }
                });
    }

    private void confirmScanDestination(BookPageOcrScanner.BookOcrResult result,
            SchoolBookChapterEntity chapter, long anchor, boolean after) {
        if (!canAssign(result)) return;
        long scannedBytes = 0L;
        for (BookPageOcrScanner.PageOcrText page : result.getPages()) {
            long bytes = com.tridev.studysaathi.ui.ScanPageUi.bytes(this,
                    com.tridev.studysaathi.ui.ScanPageUi.uri(page.getPageImagePath()));
            if (bytes < 0L) { scannedBytes = -1L; break; }
            scannedBytes += bytes;
        }
        com.tridev.studysaathi.ui.ScanChapterDialogs.confirm(this, chapter, result.getPages().size(), scannedBytes,
                () -> saveToExactChapter(result, chapter, anchor, after));
    }

    private void saveToExactChapter(BookPageOcrScanner.BookOcrResult result,
            SchoolBookChapterEntity chapter, long anchor, boolean after) {
        saveToExactChapter(result, chapter, anchor, after, false);
    }
    private void saveToExactChapter(BookPageOcrScanner.BookOcrResult result,
            SchoolBookChapterEntity chapter, long anchor, boolean after, boolean replace) {
        if (!canAssign(result)) return;
        reviewChapterId = chapter.getChapterRowId();
        reviewChapterTitle = chapter.getDisplayTitle();
        int first = result.getPages().get(0).getPageNumber();
        int last = result.getPages().get(result.getPages().size() - 1).getPageNumber();
        if (importRequest != null) importRequest.markExtractingContent();
        savePageDrafts(result, java.util.Collections.singletonList(
                new BookChapterPageImportCoordinator.BoundaryInput(reviewChapterId,
                        Math.max(1, chapter.getSortOrder()), reviewChapterTitle, first, last, anchor, after, replace)));
    }

    private void createScanChapter(BookPageOcrScanner.BookOcrResult result) {
        android.widget.EditText title = new android.widget.EditText(this);
        title.setSingleLine(true);
        title.setHint("Chapter title");
        LinearLayout container = new LinearLayout(this);
        container.setPadding(draftDp(20), draftDp(8), draftDp(20), 0);
        container.addView(title, new LinearLayout.LayoutParams(-1, -2));
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Create new chapter").setView(container)
                .setNegativeButton(android.R.string.cancel, null).setPositiveButton("Create & add pages", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String value = title.getText().toString().trim();
                    if (value.isEmpty()) { title.setError("Enter chapter title"); return; }
                    if (!canAssign(result)) { dialog.dismiss(); return; }
                    dialog.dismiss();
                    extractingPages = true;
                    setSelectionControlsEnabled(false);
                    chapterRepository.getNextSortOrder(bookRowId, new SchoolBookChapterRepository.SortOrderCallback() {
                        @Override public void onSuccess(int order) {
                            if (!canUpdateScreen() || result != latestOcrResult) return;
                            SchoolBookChapterEntity chapter = new SchoolBookChapterEntity();
                            chapter.setBookRowId(bookRowId);
                            chapter.setChapterId(SchoolBookChapterEntity.createChapterId());
                            chapter.setChapterNumber(String.valueOf(Math.max(1, order)));
                            chapter.setChapterTitleEnglish(value);
                            chapter.setSortOrder(order);
                            chapter.setContentSource(SchoolBookChapterEntity.CONTENT_SOURCE_PARENT_MANUAL);
                            chapter.setCreatedAt(System.currentTimeMillis());
                            chapter.setUpdatedAt(System.currentTimeMillis());
                            chapterRepository.insertChapter(chapter, new SchoolBookChapterRepository.InsertChapterCallback() {
                                @Override public void onSuccess(long id) {
                                    if (!canUpdateScreen()) return;
                                    extractingPages = false;
                                    setSelectionControlsEnabled(true);
                                    chapter.setChapterRowId(id);
                                    saveToExactChapter(result, chapter, -1L, true);
                                }
                                @Override public void onError(@NonNull Exception error) { failChapterCreation(error); }
                            });
                        }
                        @Override public void onError(@NonNull Exception error) { failChapterCreation(error); }
                    });
                }));
        dialog.show();
    }

    private void failChapterCreation(Exception error) {
        if (!canUpdateScreen()) return;
        extractingPages = false;
        setSelectionControlsEnabled(true);
        showMessage(readableMessage(error, "Could not create chapter. Scan draft is safe."));
    }

    private void importPageWiseChapterDrafts() {
        BookPageOcrScanner.BookOcrResult ocrResult =
                latestOcrResult;

        if (ocrResult == null) {
            showMessage(
                    "Book OCR result is no longer available. "
                            + "Please run the import again."
            );
            return;
        }

        if (approvedBoundaries.isEmpty()) {
            showMessage(
                    "At least one approved chapter is required."
            );
            return;
        }

        ArrayList<BookChapterPageImportCoordinator
                .BoundaryInput> boundaryInputs =
                new ArrayList<>();

        try {
            for (BookChapterBoundaryReviewActivity
                    .ApprovedChapterBoundary boundary
                    : approvedBoundaries) {

                boundaryInputs.add(
                        new BookChapterPageImportCoordinator
                                .BoundaryInput(
                                boundary.getApprovedOrder(),
                                boundary.getApprovedTitle(),
                                boundary.getStartPage(),
                                boundary.getEndPage()
                        )
                );
            }
        } catch (IllegalArgumentException exception) {
            showMessage(
                    readableMessage(
                            exception,
                            "Approved chapter ranges are invalid."
                    )
            );
            return;
        }

        savePageDrafts(ocrResult, boundaryInputs);
    }

    private void savePageDrafts(BookPageOcrScanner.BookOcrResult ocrResult,
                                List<BookChapterPageImportCoordinator.BoundaryInput> boundaryInputs) {
        binding.assignBookScanToChapter.setVisibility(View.GONE);
        extractingPages = true;
        binding.bookLearningImportProgressCard
                .setVisibility(View.VISIBLE);

        binding.bookLearningImportProgressTitleTextView
                .setText(
                        "Saving page-wise chapter drafts"
                );

        binding.bookLearningImportProgressMessageTextView
                .setText(
                        "हर PDF page को अलग Kinder reader page "
                                + "बनाया जा रहा है…"
                );

        binding.bookLearningImportProgressIndicator
                .setIndeterminate(true);

        setSelectionControlsEnabled(false);

        pageImportCoordinator.importPageDrafts(
                bookRowId,
                ocrResult,
                boundaryInputs,
                new BookChapterPageImportCoordinator
                        .ImportCallback() {

                    @Override
                    public void onProgress(
                            int completedChapters,
                            int totalChapters,
                            @NonNull String chapterTitle,
                            int savedPageCount
                    ) {
                        if (!canUpdateScreen()) {
                            return;
                        }

                        binding.bookLearningImportProgressIndicator
                                .setIndeterminate(false);

                        binding.bookLearningImportProgressIndicator
                                .setMax(
                                        Math.max(
                                                totalChapters,
                                                1
                                        )
                                );

                        binding.bookLearningImportProgressIndicator
                                .setProgressCompat(
                                        completedChapters,
                                        true
                                );

                        binding.bookLearningImportProgressTitleTextView
                                .setText(
                                        "Saving page-wise chapter drafts"
                                );

                        binding.bookLearningImportProgressMessageTextView
                                .setText(
                                        completedChapters
                                                + " / "
                                                + totalChapters
                                                + " chapters • "
                                                + chapterTitle
                                                + " • "
                                                + savedPageCount
                                                + " pages saved"
                                );
                    }

                    @Override
                    public void onSuccess(
                            @NonNull BookChapterPageImportCoordinator
                                    .ImportResult result
                    ) {
                        BookLearningImportRequest request = importRequest;
                        if (request != null && result.getImportedPageCount() > 0) {
                            request.markPendingParentReview();
                            pageExtractor.discardPreparedPages(request.getRequestId());
                            if (!scannedPages.isEmpty() && result.getImportedPageCount() == scannedPages.size()) {
                                List<File> completed = new ArrayList<>(savedScanFiles);
                                SCAN_STORAGE.execute(() -> {
                                    try {
                                        List<File> remaining = scanDraftStore.clearIfUnchanged(completed);
                                        runOnUiThread(() -> {
                                            if (!canUpdateScreen()) return;
                                            savedScanFiles = remaining;
                                            scannedPages.clear();
                                            updateScanDraftControls();
                                            showDraftThumbnails(remaining);
                                        });
                                    } catch (IOException error) {
                                        runOnUiThread(() -> {
                                            if (canUpdateScreen()) showMessage("Pages imported. The scan draft is still on this phone.");
                                        });
                                    }
                                });
                            }
                        }
                        if (!canUpdateScreen()) return;

                        binding.bookLearningImportProgressIndicator
                                .setIndeterminate(false);

                        binding.bookLearningImportProgressIndicator
                                .setMax(1);

                        binding.bookLearningImportProgressIndicator
                                .setProgressCompat(
                                        1,
                                        false
                                );

                        extractingPages = false;
                        setSelectionControlsEnabled(true);

                        binding.startBookLearningImportButton
                                .setEnabled(true);

                        binding.startBookLearningImportButton
                                .setText(
                                        "Step 3 • Review Saved Chapters"
                                );

                        draftsReadyForReview = result.getImportedPageCount() > 0;
                        if (!draftsReadyForReview) {
                            binding.startBookLearningImportButton.setText("Choose Chapter / Retry");
                            latestBoundaryResult = null;
                            binding.assignBookScanToChapter.setVisibility(View.VISIBLE);
                            showMessage("No new pages saved. Choose an exact chapter or check duplicate pages. Scan draft is safe.");
                        }

                        binding.bookLearningImportProgressTitleTextView
                                .setText(
                                        draftsReadyForReview ? "Page-wise drafts ready" : "No new pages saved"
                                );

                        binding.bookLearningImportProgressMessageTextView
                                .setText(
                                        result.getImportedChapterCount()
                                                + " chapters and "
                                                + result.getImportedPageCount()
                                                + " pages saved for Parent review. "
                                                + result.getProtectedChapterCount()
                                                + " chapters need an explicit target. "
                                                + result.getUnmatchedChapterCount()
                                                + " chapters could not be matched."
                                                + (result.getImportedPageCount() == 0 ? "\nSource scan retained. Select a chapter or check for duplicate pages." : "")
                                );

                        showMessage(
                                result.getImportedPageCount()
                                        + " page-wise drafts saved."
                        );
                    }

                    @Override
                    public void onError(
                            @NonNull Exception exception
                    ) {
                        if (!canUpdateScreen()) {
                            return;
                        }

                        binding.bookLearningImportProgressIndicator
                                .setIndeterminate(false);

                        extractingPages = false;
                        setSelectionControlsEnabled(true);
                        binding.assignBookScanToChapter.setVisibility(View.VISIBLE);

                        binding.bookLearningImportProgressTitleTextView
                                .setText(
                                        "Page-wise draft save failed"
                                );

                        String message =
                                readableMessage(
                                        exception,
                                        "Page-wise chapter drafts "
                                                + "could not be saved."
                                );

                        binding.bookLearningImportProgressMessageTextView
                                .setText(message);

                        showMessage(message);
                    }
                }
        );
    }

    private void extractApprovedChapterContents() {
        BookPageOcrScanner.BookOcrResult ocrResult =
                latestOcrResult;

        if (ocrResult == null) {
            showMessage(
                    "Book OCR result is no longer available. "
                            + "Please run the import again."
            );
            return;
        }

        extractedChapterContents.clear();

        try {
            for (BookChapterBoundaryReviewActivity
                    .ApprovedChapterBoundary boundary
                    : approvedBoundaries) {

                extractedChapterContents.add(
                        BookChapterSectionExtractor.extract(
                                ocrResult,
                                boundary.getApprovedOrder(),
                                boundary.getApprovedTitle(),
                                boundary.getStartPage(),
                                boundary.getEndPage()
                        )
                );
            }
        } catch (IllegalArgumentException
                 | IllegalStateException exception) {
            extractedChapterContents.clear();

            showMessage(
                    readableMessage(
                            exception,
                            "Chapter content extraction failed."
                    )
            );
            return;
        }

        int chaptersWithExamples = 0;
        int chaptersWithExercises = 0;
        int carefulReviewCount = 0;

        for (BookChapterSectionExtractor
                .ExtractedChapterContent content
                : extractedChapterContents) {

            if (content.hasExamples()) {
                chaptersWithExamples++;
            }

            if (content.hasExercises()) {
                chaptersWithExercises++;
            }

            if (content.requiresCarefulReview()) {
                carefulReviewCount++;
            }
        }

        binding.bookLearningImportProgressTitleTextView
                .setText(
                        "Chapter content extracted"
                );

        binding.bookLearningImportProgressMessageTextView
                .setText(
                        extractedChapterContents.size()
                                + " chapters तैयार हैं। "
                                + chaptersWithExamples
                                + " में examples, "
                                + chaptersWithExercises
                                + " में exercises मिलीं। "
                                + carefulReviewCount
                                + " chapters को careful content "
                                + "review चाहिए।"
                );

        binding.startBookLearningImportButton
                .setText(
                        "Content Extracted"
                );

        binding.startBookLearningImportButton
                .setEnabled(false);

        showMessage(
                extractedChapterContents.size()
                        + " chapters का content अलग हो गया।"
        );

        saveExtractedContentDrafts();
    }

    private void saveExtractedContentDrafts() {
        if (extractedChapterContents.isEmpty()) {
            showMessage(
                    "No extracted chapter content is available."
            );
            return;
        }

        binding.bookLearningImportProgressTitleTextView
                .setText(
                        "Saving Parent review drafts"
                );

        binding.bookLearningImportProgressMessageTextView
                .setText(
                        "Extracted content को सही existing "
                                + "chapters से safely match किया "
                                + "जा रहा है…"
                );

        binding.bookLearningImportProgressIndicator
                .setIndeterminate(true);

        setSelectionControlsEnabled(false);

        extractedContentSaveCoordinator.saveDrafts(
                bookRowId,
                extractedChapterContents,
                new BookExtractedContentSaveCoordinator
                        .SaveCallback() {

                    @Override
                    public void onSuccess(
                            @NonNull BookExtractedContentSaveCoordinator
                                    .SaveResult result
                    ) {
                        if (!canUpdateScreen()) {
                            return;
                        }

                        binding.bookLearningImportProgressIndicator
                                .setIndeterminate(false);

                        binding.bookLearningImportProgressIndicator
                                .setMax(1);

                        binding.bookLearningImportProgressIndicator
                                .setProgressCompat(
                                        1,
                                        false
                                );

                        BookLearningImportRequest request =
                                importRequest;

                        if (request != null
                                && result.getSavedDraftCount() > 0) {
                            request.markPendingParentReview();
                        }

                        binding.bookLearningImportProgressTitleTextView
                                .setText(
                                        "Parent review drafts ready"
                                );

                        binding.bookLearningImportProgressMessageTextView
                                .setText(
                                        result.getSavedDraftCount()
                                                + " drafts saved, "
                                                + result
                                                .getExistingContentSkippedCount()
                                                + " existing content "
                                                + "protected, "
                                                + result
                                                .getUnmatchedChapterCount()
                                                + " unmatched chapters। "
                                                + "Chapter cards खोलकर "
                                                + "content review/approve करें।"
                                );

                        setSelectionControlsEnabled(true);

                        binding.startBookLearningImportButton
                                .setText(
                                        "Step 3 • Review Saved Chapters"
                                );

                        binding.startBookLearningImportButton
                                .setEnabled(true);

                        draftsReadyForReview = true;

                        showMessage(
                                result.getSavedDraftCount()
                                        + " chapter drafts safely saved."
                        );
                    }

                    @Override
                    public void onError(
                            @NonNull Exception exception
                    ) {
                        if (!canUpdateScreen()) {
                            return;
                        }

                        binding.bookLearningImportProgressIndicator
                                .setIndeterminate(false);

                        setSelectionControlsEnabled(true);

                        binding.bookLearningImportProgressTitleTextView
                                .setText(
                                        "Drafts could not be saved"
                                );

                        binding.bookLearningImportProgressMessageTextView
                                .setText(
                                        readableMessage(
                                                exception,
                                                "Please review the exact "
                                                        + "chapter list "
                                                        + "and try again."
                                        )
                                );

                        showMessage(
                                readableMessage(
                                        exception,
                                        "Chapter drafts could not be saved."
                                )
                        );
                    }
                }
        );
    }

    private void openSavedChaptersForReview() {
        Intent reviewIntent = reviewChapterId > 0
                ? SchoolBookChapterPageReviewActivity.createIntent(this, reviewChapterId, reviewChapterTitle)
                : SchoolBookChaptersActivity.createContentReviewIntent(
                        this,
                        bookRowId,
                        bookTitle
                );

        try {
            startActivity(reviewIntent);
            setResult(Activity.RESULT_OK);
            finish();
        } catch (RuntimeException exception) {
            showMessage(
                    readableMessage(
                            exception,
                            "Saved chapters अभी नहीं खुल सके।"
                    )
            );
        }
    }

    private boolean canUpdateScreen() {
        return binding != null
                && !isFinishing()
                && !isDestroyed();
    }

    private void setSelectionControlsEnabled(
            boolean enabled
    ) {
        enabled = enabled && !savingScan && !openingScanner;
        binding.chooseBookLearningSourceButton.setEnabled(enabled);
        binding.discardBookScanDraft.setEnabled(enabled);
        binding.useBookScanDraft.setEnabled(enabled);
        binding.scanBookLearningSourceButton.setEnabled(enabled && !openingScanner);
        binding.assignBookScanToChapter.setEnabled(enabled && !openingScanner && !draftsReadyForReview);

        binding.cancelBookLearningImportButton
                .setEnabled(
                        enabled
                                || extractingPages
                );

        binding.startBookLearningImportButton
                .setEnabled(
                        enabled
                                && importRequest != null
                );
    }

    @NonNull
    private static String createSourceDetails(
            @NonNull BookLearningImportRequest request
    ) {
        String sourceLabel =
                request.isPdf()
                        ? "PDF"
                        : "Image";

        return sourceLabel
                + " • "
                + formatFileSize(
                request.getSourceSizeBytes()
        );
    }

    @NonNull
    private static String formatFileSize(
            long sizeBytes
    ) {
        if (sizeBytes <= 0L) {
            return "Size unavailable";
        }

        if (sizeBytes < 1024L) {
            return sizeBytes + " B";
        }

        double sizeKb =
                sizeBytes / 1024.0;

        if (sizeKb < 1024.0) {
            return String.format(
                    Locale.getDefault(),
                    "%.1f KB",
                    sizeKb
            );
        }

        double sizeMb =
                sizeKb / 1024.0;

        return String.format(
                Locale.getDefault(),
                "%.1f MB",
                sizeMb
        );
    }

    @NonNull
    private static String readableMessage(
            @NonNull Exception exception,
            @NonNull String fallback
    ) {
        String message =
                safeText(
                        exception.getMessage()
                );

        return message.isEmpty()
                ? fallback
                : message;
    }

    private void showMessage(
            @NonNull String message
    ) {
        if (binding == null) {
            return;
        }

        Snackbar.make(
                binding.getRoot(),
                message,
                Snackbar.LENGTH_LONG
        ).show();
    }

    @NonNull
    private static String safeText(
            @Nullable String value
    ) {
        return value == null
                ? ""
                : value.trim();
    }
}
