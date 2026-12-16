package com.tridev.studysaathi;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tridev.studysaathi.data.content.parser
        .BookChapterBoundaryDetector;
import com.tridev.studysaathi.databinding
        .ActivityBookChapterBoundaryReviewBinding;
import com.tridev.studysaathi.ui.adapter
        .BookChapterBoundaryReviewAdapter;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public final class BookChapterBoundaryReviewActivity
        extends AppCompatActivity {

    public static final String EXTRA_DETECTION_RESULT =
            "extra_detection_result";

    public static final String EXTRA_BOOK_TITLE =
            "extra_book_title";

    public static final String EXTRA_APPROVED_BOUNDARIES =
            "extra_approved_boundaries";

    private ActivityBookChapterBoundaryReviewBinding binding;

    private BookChapterBoundaryReviewAdapter adapter;
    private static final String STATE_REMOVED_CHAPTERS = "removed_chapters";
    private final ArrayList<Integer> removedChapters = new ArrayList<>();

    private BookChapterBoundaryDetector.DetectionResult
            detectionResult;

    @NonNull
    private String bookTitle = "";

    @NonNull
    public static Intent createIntent(
            @NonNull Context context,
            @NonNull BookChapterBoundaryDetector
                    .DetectionResult detectionResult,
            @Nullable String bookTitle
    ) {
        Intent intent =
                new Intent(
                        context,
                        BookChapterBoundaryReviewActivity.class
                );

        intent.putExtra(
                EXTRA_DETECTION_RESULT,
                detectionResult
        );

        intent.putExtra(
                EXTRA_BOOK_TITLE,
                safeText(bookTitle)
        );

        return intent;
    }

    @Override
    protected void onCreate(
            @Nullable Bundle savedInstanceState
    ) {
        super.onCreate(savedInstanceState);

        binding =
                ActivityBookChapterBoundaryReviewBinding
                        .inflate(
                                getLayoutInflater()
                        );

        setContentView(
                binding.getRoot()
        );

        readArguments();

        if (detectionResult == null
                || !detectionResult.isSuccessful()) {
            showMessage(
                    "Detected chapter details are missing."
            );
            finish();
            return;
        }

        if (savedInstanceState != null) {
            ArrayList<Integer> restored = savedInstanceState.getIntegerArrayList(STATE_REMOVED_CHAPTERS);
            if (restored != null) removedChapters.addAll(restored);
        }
        setupToolbar();
        setupList();
        setupButtons();
        showDetectionSummary();
        ArrayList<String> paths = getIntent().getStringArrayListExtra("scan_preview_paths");
        ArrayList<String> sizes = getIntent().getStringArrayListExtra("scan_digital_bytes");
        if (paths != null && !paths.isEmpty()) {
            android.widget.TextView link = new android.widget.TextView(this);
            link.setText("View original scans · " + paths.size() + " pages");
            link.setTextSize(14);
            link.setGravity(android.view.Gravity.CENTER);
            link.setPadding(8, 12, 8, 12);
            android.view.ViewGroup parent = (android.view.ViewGroup) binding.chapterBoundaryReviewRecyclerView.getParent();
            if (parent instanceof android.widget.LinearLayout) {
                parent.addView(link, parent.indexOfChild(binding.chapterBoundaryReviewRecyclerView));
                link.setOnClickListener(v -> {
                    List<android.net.Uri> uris = new ArrayList<>();
                    for (String path : paths) uris.add(com.tridev.studysaathi.ui.ScanPageUi.uri(path));
                    String[] labels = new String[paths.size()];
                    for (int i=0;i<paths.size();i++) {
                        String digital = sizes != null && i < sizes.size() ? com.tridev.studysaathi.ui.ScanPageUi.size(Long.parseLong(sizes.get(i))) : "Pending";
                        labels[i] = "Page " + (i+1) + " · " + com.tridev.studysaathi.ui.ScanPageUi.size(this, uris.get(i)) + " · Digital " + digital;
                    }
                    new MaterialAlertDialogBuilder(this).setTitle("Original scans").setItems(labels,
                            (dialog, index) -> com.tridev.studysaathi.ui.ScanPageUi.show(this, uris, index)).setNegativeButton(android.R.string.cancel,null).show();
                });
            }
        }
    }

    @SuppressWarnings("deprecation")
    private void readArguments() {
        Serializable serializable =
                getIntent().getSerializableExtra(
                        EXTRA_DETECTION_RESULT
                );

        if (serializable
                instanceof BookChapterBoundaryDetector
                .DetectionResult) {

            detectionResult =
                    (BookChapterBoundaryDetector
                            .DetectionResult) serializable;
        }

        bookTitle =
                safeText(
                        getIntent().getStringExtra(
                                EXTRA_BOOK_TITLE
                        )
                );
    }

    private void setupToolbar() {
        binding.chapterBoundaryReviewToolbar
                .setNavigationOnClickListener(
                        ignored -> finish()
                );

        if (!bookTitle.isEmpty()) {
            binding.chapterBoundaryReviewToolbar
                    .setSubtitle(bookTitle);
        }
    }

    private void setupList() {
        adapter =
                new BookChapterBoundaryReviewAdapter(
                        hasCandidates ->
                                binding
                                        .approveChapterBoundariesButton
                                        .setEnabled(
                                                hasCandidates
                                        ),
                        this::confirmRemoveCandidate
                );

        binding.chapterBoundaryReviewRecyclerView
                .setLayoutManager(
                        new LinearLayoutManager(this)
                );

        binding.chapterBoundaryReviewRecyclerView
                .setHasFixedSize(false);

        binding.chapterBoundaryReviewRecyclerView
                .setAdapter(adapter);

        List<BookChapterBoundaryDetector.ChapterBoundaryCandidate> candidates = new ArrayList<>();
        for (BookChapterBoundaryDetector.ChapterBoundaryCandidate candidate
                : detectionResult.getChapterCandidates()) {
            if (!removedChapters.contains(candidate.getDetectedOrder())) candidates.add(candidate);
        }
        adapter.submitCandidates(candidates);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putIntegerArrayList(STATE_REMOVED_CHAPTERS, removedChapters);
    }

    private void confirmRemoveCandidate(BookChapterBoundaryReviewAdapter.ReviewInput input) {
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.study_scan_remove_chapter_title)
                .setMessage(getString(R.string.study_scan_remove_chapter_message, input.getTitle()))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.study_scan_delete, (confirmation, which) -> {
                    removedChapters.add(input.getDetectedOrder());
                    adapter.removeCandidate(input);
                    showDetectionSummary();
                }).show();
        dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setTextColor(
                com.google.android.material.color.MaterialColors.getColor(binding.getRoot(),
                        com.google.android.material.R.attr.colorError, 0xffb52e32));
    }

    private void setupButtons() {
        binding.approveChapterBoundariesButton
                .setOnClickListener(
                        ignored ->
                                approveBoundaries()
                );

        binding.cancelChapterBoundaryReviewButton
                .setOnClickListener(
                        ignored -> finish()
                );
    }

    private void showDetectionSummary() {
        int totalCandidates = adapter.getItemCount();

        int carefulReviewCount = 0;

        for (BookChapterBoundaryDetector
                .ChapterBoundaryCandidate candidate
                : detectionResult
                .getChapterCandidates()) {

            if (!removedChapters.contains(candidate.getDetectedOrder())
                    && candidate.requiresCarefulReview()) {
                carefulReviewCount++;
            }
        }

        binding.chapterBoundaryReviewSummaryTextView
                .setText(
                        totalCandidates == 0 ? getString(R.string.study_scan_no_chapters)
                                : totalCandidates + (totalCandidates == 1
                                        ? " detected chapter" : " detected chapters")
                );

        binding.chapterBoundaryReviewBookTitleTextView
                .setText(
                        bookTitle.isEmpty()
                                ? "Exact school book"
                                : bookTitle
                );

        binding.chapterBoundaryReviewWarningTextView
                .setText(
                        "Title और page range जल्दी से जाँचें। "
                                + carefulReviewCount
                                + (carefulReviewCount == 1
                                ? " chapter को extra check चाहिए।"
                                : " chapters को extra check चाहिए।")
                );
    }

    private void approveBoundaries() {
        BookChapterBoundaryReviewAdapter
                .ReviewValidationResult validationResult =
                adapter.validateAndCollect(
                        detectionResult
                                .getScannedPageCount()
                );

        if (!validationResult.isValid()) {
            showMessage(
                    validationResult.getMessage()
            );
            return;
        }

        showLoading(true);

        ArrayList<ApprovedChapterBoundary>
                approvedBoundaries =
                new ArrayList<>();

        List<BookChapterBoundaryReviewAdapter
                .ReviewInput> includedInputs =
                validationResult.getIncludedInputs();

        for (int index = 0;
             index < includedInputs.size();
             index++) {

            BookChapterBoundaryReviewAdapter
                    .ReviewInput input =
                    includedInputs.get(index);

            approvedBoundaries.add(
                    new ApprovedChapterBoundary(
                            index + 1,
                            input.getDetectedOrder(),
                            input.getDetectedHeading(),
                            input.getTitle(),
                            input.getStartPage(),
                            input.getEndPage(),
                            input.getConfidence(),
                            input.getDetectionReason()
                    )
            );
        }

        Intent resultIntent =
                new Intent();

        resultIntent.putExtra(
                EXTRA_APPROVED_BOUNDARIES,
                approvedBoundaries
        );

        setResult(
                Activity.RESULT_OK,
                resultIntent
        );

        finish();
    }

    private void showLoading(
            boolean loading
    ) {
        binding.chapterBoundaryReviewLoadingContainer
                .setVisibility(
                        loading
                                ? View.VISIBLE
                                : View.GONE
                );

        binding.chapterBoundaryReviewRecyclerView
                .setVisibility(
                        loading
                                ? View.GONE
                                : View.VISIBLE
                );

        binding.chapterBoundaryReviewActionsContainer
                .setVisibility(
                        loading
                                ? View.GONE
                                : View.VISIBLE
                );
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

    public static final class ApprovedChapterBoundary
            implements Serializable {

        private static final long serialVersionUID = 1L;

        private final int approvedOrder;
        private final int detectedOrder;

        @NonNull
        private final String detectedHeading;

        @NonNull
        private final String approvedTitle;

        private final int startPage;
        private final int endPage;
        private final float originalConfidence;

        @NonNull
        private final String detectionReason;

        private ApprovedChapterBoundary(
                int approvedOrder,
                int detectedOrder,
                @NonNull String detectedHeading,
                @NonNull String approvedTitle,
                int startPage,
                int endPage,
                float originalConfidence,
                @NonNull String detectionReason
        ) {
            this.approvedOrder = approvedOrder;
            this.detectedOrder = detectedOrder;
            this.detectedHeading = detectedHeading;
            this.approvedTitle = approvedTitle;
            this.startPage = startPage;
            this.endPage = endPage;
            this.originalConfidence =
                    originalConfidence;
            this.detectionReason =
                    detectionReason;
        }

        public int getApprovedOrder() {
            return approvedOrder;
        }

        public int getDetectedOrder() {
            return detectedOrder;
        }

        @NonNull
        public String getDetectedHeading() {
            return detectedHeading;
        }

        @NonNull
        public String getApprovedTitle() {
            return approvedTitle;
        }

        public int getStartPage() {
            return startPage;
        }

        public int getEndPage() {
            return endPage;
        }

        public float getOriginalConfidence() {
            return originalConfidence;
        }

        @NonNull
        public String getDetectionReason() {
            return detectionReason;
        }
    }
}
