package com.tridev.studysaathi;

import android.content.Context;
import android.content.Intent;
import android.content.ClipData;
import android.net.Uri;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.FileProvider;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tridev.studysaathi.data.content.storage.DigitalChapterFiles;
import com.tridev.studysaathi.ui.ChapterDiagramCropView;
import com.tridev.studysaathi.ui.ScanDialogs;
import com.tridev.studysaathi.ui.ScanPageUi;
import com.tridev.studysaathi.ui.OcrParagraphs;
import com.tridev.studysaathi.data.content.storage.MaterialStorageSummary;
import java.io.IOException;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.snackbar.Snackbar;
import com.tridev.studysaathi.data.local.entity
        .SchoolBookChapterPageEntity;
import com.tridev.studysaathi.data.repository
        .SchoolBookChapterPageRepository;
import com.tridev.studysaathi.databinding
        .ActivitySchoolBookChapterPageReviewBinding;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Parent को OCR से बनी हर chapter page अलग-अलग दिखाकर approval लेने वाली screen.
 */
public final class SchoolBookChapterPageReviewActivity
        extends AppCompatActivity {

    public static final String EXTRA_CHAPTER_ROW_ID =
            "extra_page_review_chapter_row_id";

    public static final String EXTRA_CHAPTER_TITLE =
            "extra_page_review_chapter_title";

    private static final long INVALID_ROW_ID = 0L;
    private static final int MAX_IMAGE_SIDE = 1600;

    private ActivitySchoolBookChapterPageReviewBinding binding;

    private SchoolBookChapterPageRepository pageRepository;

    @NonNull
    private final ArrayList<SchoolBookChapterPageEntity> pages =
            new ArrayList<>();

    private long chapterRowId = INVALID_ROW_ID;

    @NonNull
    private String chapterTitle = "Chapter";

    private int currentPageIndex = 0;
    private boolean savingApproval = false;
    private boolean geminiRunning;
    private volatile boolean geminiStopRequested;
    private final java.util.concurrent.ExecutorService geminiWorker = java.util.concurrent.Executors.newSingleThreadExecutor();
    private java.util.concurrent.Future<?> geminiJob;

    @NonNull
    public static Intent createIntent(
            @NonNull Context context,
            long chapterRowId,
            @Nullable String chapterTitle
    ) {
        Intent intent =
                new Intent(
                        context,
                        SchoolBookChapterPageReviewActivity.class
                );

        intent.putExtra(
                EXTRA_CHAPTER_ROW_ID,
                chapterRowId
        );

        intent.putExtra(
                EXTRA_CHAPTER_TITLE,
                safeText(chapterTitle)
        );

        return intent;
    }

    @Override
    protected void onCreate(
            @Nullable Bundle savedInstanceState
    ) {
        super.onCreate(savedInstanceState);

        binding =
                ActivitySchoolBookChapterPageReviewBinding
                        .inflate(getLayoutInflater());

        setContentView(binding.getRoot());

        pageRepository =
                new SchoolBookChapterPageRepository(this);

        readArguments();
        setupToolbar();
        setupButtons();

        if (chapterRowId <= INVALID_ROW_ID) {
            showMessage(
                    "A valid exact chapter is required."
            );
            finish();
            return;
        }

        loadPages();
    }

    private void readArguments() {
        chapterRowId =
                getIntent().getLongExtra(
                        EXTRA_CHAPTER_ROW_ID,
                        INVALID_ROW_ID
                );

        String suppliedTitle =
                safeText(
                        getIntent().getStringExtra(
                                EXTRA_CHAPTER_TITLE
                        )
                );

        if (!suppliedTitle.isEmpty()) {
            chapterTitle = suppliedTitle;
        }
    }

    private void setupToolbar() {
        binding.chapterPageReviewToolbar
                .setNavigationOnClickListener(
                        ignored -> finish()
                );
    }

    private boolean showOcr;
    private void updateReviewTab() {
        boolean has = !pages.isEmpty();
        binding.chapterPageReviewSourceCard.setVisibility(has && !showOcr ? View.VISIBLE : View.GONE);
        binding.chapterPageReviewMatterCard.setVisibility(has && showOcr ? View.VISIBLE : View.GONE);
        binding.geminiOcrCard.setVisibility(has && showOcr ? View.VISIBLE : View.GONE);
        binding.chapterReviewOriginalTab.setChecked(!showOcr);
        binding.chapterReviewOcrTab.setChecked(showOcr);
    }
    private void setupButtons() {
        com.google.android.material.button.MaterialButton addPages = binding.chapterReviewAddPages;
        binding.chapterReviewOriginalTab.setOnClickListener(v -> { showOcr = false; updateReviewTab(); });
        binding.chapterReviewOcrTab.setOnClickListener(v -> { showOcr = true; updateReviewTab(); });
        binding.chapterReviewManagePages.setOnClickListener(v -> showPageGrid());
        android.view.ViewGroup host = (android.view.ViewGroup) binding.chapterPageReviewSourceCard.getParent();
        if (host instanceof android.widget.LinearLayout) {

            addPages.setOnClickListener(view -> new com.tridev.studysaathi.data.repository.SchoolBookChapterRepository(this)
                    .getChapterByRowId(chapterRowId, new com.tridev.studysaathi.data.repository.SchoolBookChapterRepository.SingleChapterCallback() {
                        @Override public void onSuccess(@androidx.annotation.Nullable com.tridev.studysaathi.data.local.entity.SchoolBookChapterEntity chapter) {
                            if (chapter != null && !isFinishing()) {
                                startActivity(BookLearningImportActivity.createChapterIntent(
                                        SchoolBookChapterPageReviewActivity.this, chapter.getBookRowId(), chapter));
                            }
                        }
                        @Override public void onError(@NonNull Exception error) {
                            android.widget.Toast.makeText(SchoolBookChapterPageReviewActivity.this,
                                    "Could not load chapter", android.widget.Toast.LENGTH_SHORT).show();
                        }
                    }));
        }
        binding.chapterPageReviewPreviousButton
                .setOnClickListener(
                        ignored -> moveToPage(
                                currentPageIndex - 1
                        )
                );

        binding.chapterPageReviewNextButton
                .setOnClickListener(
                        ignored -> moveToPage(
                                currentPageIndex + 1
                        )
                );

        binding.chapterReviewPageList.setOnClickListener(view -> showPageGrid());
        binding.chapterReviewEditText.setOnClickListener(view -> editPageText());
        binding.chapterReviewRawOcr.setOnClickListener(v -> {
            boolean raw = !binding.chapterPageReviewExplanationTextView.isRawMode();
            com.tridev.studysaathi.data.content.scanner.GeminiOcrDraft draft = currentGeminiDraft();
            SchoolBookChapterPageEntity current = getCurrentPage();
            if (draft != null && current != null) {
                binding.chapterPageReviewExplanationTextView.setText(raw ? draft.before : current.getRawOcrText());
            }
            binding.chapterPageReviewExplanationTextView.setRawMode(raw);
            binding.chapterReviewRawOcr.setText(raw ? "Smart OCR" : "Raw OCR");
        });
        binding.chapterReviewCompareOcr.setOnClickListener(v -> {
            if (currentGeminiDraft() != null) showGeminiComparison();
            else compareOcr();
        });
        binding.geminiImprovePage.setOnClickListener(v -> {
            if (currentGeminiDraft() != null) showGeminiComparison();
            else confirmGemini(false);
        });
        binding.geminiImproveChapter.setOnClickListener(v -> confirmGemini(true));
        binding.geminiCancel.setOnClickListener(v -> {
            geminiStopRequested = true;
            binding.geminiCancel.setEnabled(false);
            binding.geminiStatus.setText("Stopping safely…");
        });
        binding.chapterReviewCropDiagram.setOnClickListener(view -> cropDiagram());
        binding.chapterReviewShareDigital.setOnClickListener(view -> shareDigitalChapter());

        binding.chapterPageReviewSaveButton
                .setOnClickListener(
                        ignored -> saveCurrentApproval()
                );

        binding.chapterPageReviewApproveAllButton
                .setOnClickListener(
                        ignored -> approveAllPages()
                );
    }

    private boolean reviewResumed;
    @Override protected void onResume() {
        super.onResume();
        if (reviewResumed && chapterRowId > 0 && !geminiRunning && !savingApproval) loadPages();
        reviewResumed = true;
    }

    private void loadPages() {
        showLoading(true);

        pageRepository.getPagesForChapter(
                chapterRowId,
                new SchoolBookChapterPageRepository
                        .PagesCallback() {

                    @Override
                    public void onSuccess(
                            @NonNull List<SchoolBookChapterPageEntity>
                                    loadedPages
                    ) {
                        if (!canUpdateScreen()) {
                            return;
                        }

                        showLoading(false);
                        pages.clear();
                        pages.addAll(loadedPages);

                        if (pages.isEmpty()) {
                            showEmptyState();
                            return;
                        }

                        currentPageIndex = Math.min(currentPageIndex, pages.size() - 1);
                        showCurrentPage();
                    }

                    @Override
                    public void onError(
                            @NonNull Exception exception
                    ) {
                        if (!canUpdateScreen()) {
                            return;
                        }

                        showLoading(false);
                        showMessage(
                                readableMessage(
                                        exception,
                                        "Scanned pages could not be loaded."
                                )
                        );
                    }
                }
        );
    }

    private void moveToPage(
            int requestedIndex
    ) {
        if (savingApproval
                || requestedIndex < 0
                || requestedIndex >= pages.size()) {
            return;
        }

        currentPageIndex = requestedIndex;
        showCurrentPage();

        binding.chapterPageReviewScrollView
                .smoothScrollTo(0, 0);
    }

    private void showCurrentPage() {
        SchoolBookChapterPageEntity page =
                getCurrentPage();

        if (page == null) {
            showEmptyState();
            return;
        }

        binding.chapterPageReviewChapterTitleTextView
                .setText(chapterTitle);

        binding.chapterPageReviewCounterTextView
                .setText(
                        "Page "
                                + (currentPageIndex + 1)
                                + " of "
                                + pages.size()
                                + " • Source page "
                                + page.getSourceDocumentPageNumber()
                );
        binding.chapterPageReviewCounterTextView.append("\n" + com.tridev.studysaathi.data.content.storage.MaterialStorageSummary.pageLabel(page)
                + "\nChapter — " + com.tridev.studysaathi.data.content.storage.MaterialStorageSummary.pages(pages).label());


        binding.chapterPageReviewSourceLabelTextView
                .setText(
                        "Original scanned page "
                                + page.getSourceDocumentPageNumber()
                );

        binding.chapterPageReviewTypeTextView
                .setText(
                        "Type: "
                                + readablePageType(
                                page.getPageType()
                        )
                );

        binding.chapterPageReviewTitleTextView
                .setText(
                        firstNonEmpty(
                                page.getPageTitle(),
                                "Learning page "
                                        + page.getPageOrder()
                        )
                );

        binding.chapterReviewRawOcr.setText("Raw OCR");
        binding.chapterPageReviewExplanationTextView.setRawMode(false);
        binding.chapterPageReviewExplanationTextView
                .setText(page.getRawOcrText().trim().isEmpty()
                        ? getString(R.string.study_scan_no_text) + "\n\n" + createPageMatter(page)
                        : page.getRawOcrText());

        showOptionalSection(
                binding.chapterPageReviewExamplesHeadingTextView,
                binding.chapterPageReviewExamplesTextView,
                combineLanguages(
                        page.getExamplesEnglish(),
                        page.getExamplesHindi()
                )
        );

        String exercises = formatExercises(page.getExercisesJson());
        int exerciseVisibility = exercises.isEmpty() ? View.GONE : View.VISIBLE;
        binding.chapterPageReviewExercisesHeadingTextView.setVisibility(exerciseVisibility);
        binding.chapterPageReviewExercisesTextView.setVisibility(exerciseVisibility);
        binding.chapterPageReviewExercisesTextView.setText(exercises);
        binding.chapterPageReviewExplanationTextView.setSourcePage(page.getPersistentPageImagePath());

        binding.chapterPageReviewApprovedCheckBox
                .setChecked(page.isParentApproved());

        showPageImage(
                page.getPersistentPageImagePath()
        );

        binding.chapterPageReviewApprovedCheckBox.setVisibility(View.VISIBLE);
        updateReviewTab();
        updateButtons();
    }

    private com.tridev.studysaathi.data.content.scanner.GeminiOcrDraft currentGeminiDraft() {
        SchoolBookChapterPageEntity page = getCurrentPage();
        return page == null ? null : com.tridev.studysaathi.data.content.scanner.GeminiOcrDraft.read(this, page);
    }

    private void refreshGeminiStatus() {
        if (binding == null || geminiRunning) return;
        int ready = 0;
        for (SchoolBookChapterPageEntity page : pages)
            if (com.tridev.studysaathi.data.content.scanner.GeminiOcrDraft.read(this, page) != null) ready++;
        com.tridev.studysaathi.data.content.scanner.GeminiOcrDraft draft = currentGeminiDraft();
        SchoolBookChapterPageEntity page = getCurrentPage();
        String state = draft == null ? "Online · Original scans stay safe" :
                (page.getRawOcrText().equals(draft.proposed) ? "Gemini Enhanced · Accepted" : "Gemini draft ready · Review");
        binding.geminiStatus.setText(state + (pages.isEmpty() ? "" : " · " + ready + "/" + pages.size() + " prepared"));
        binding.geminiImprovePage.setText(draft == null ? "Improve This Page" : "Review / Restore");
        if (ready == pages.size() && ready > 0) {
            binding.geminiImproveChapter.setText("All " + ready + " Ready");
            binding.geminiImproveChapter.setEnabled(false);
        } else {
            binding.geminiImproveChapter.setText(ready > 0 ? "Resume " + (pages.size() - ready) + " Pages" : "Improve All " + pages.size() + " Pages");
        }
    }

    private void confirmGemini(boolean all) {
        if (savingApproval || geminiRunning || pages.isEmpty()) return;
        final List<SchoolBookChapterPageEntity> targets = new ArrayList<>();
        if (all) targets.addAll(pages);
        else if (getCurrentPage() != null) targets.add(getCurrentPage());
        new MaterialAlertDialogBuilder(this).setTitle("Gemini Smart OCR")
                .setMessage("Send " + targets.size() + " original textbook page(s) and existing OCR to Google Gemini? "
                        + "Only send book pages you are permitted to upload; remove personal information. "
                        + "Free-tier content may be used to improve Google products. "
                        + "Drafts are saved individually; existing OCR and scans stay unchanged until you accept a draft.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Improve", (d,w) -> runGemini(targets)).show();
    }

    private void runGemini(List<SchoolBookChapterPageEntity> targets) {
        if (savingApproval || geminiRunning) return;
        geminiRunning = true;
        geminiStopRequested = false;
        savingApproval = true;
        binding.geminiCancel.setEnabled(true);
        updateButtons();
        binding.chapterPageReviewSaveButton.setText("Processing…");
        binding.geminiStatus.setText("Checking saved drafts…");
        Context app = getApplicationContext();
        geminiJob = geminiWorker.submit(() -> {
            int completed = 0, failed = 0, consecutiveFailures = 0;
            String reason = "";
            try {
                for (SchoolBookChapterPageEntity page : targets) {
                    if (geminiStopRequested || Thread.currentThread().isInterrupted()) break;
                    final int current = page.getPageOrder();
                    final int ready = completed;
                    final int errors = failed;
                    try {
                        if (com.tridev.studysaathi.data.content.scanner.GeminiOcrDraft.read(app, page) == null) {
                            String signature = com.tridev.studysaathi.data.content.scanner.GeminiOcrDraft.signature(app,page);
                            String before = page.getRawOcrText();
                            File original = DigitalChapterFiles.localScan(app, page.getPersistentPageImagePath());
                            String proposed = com.tridev.studysaathi.data.content.scanner.GeminiChapterOcr.read(app, original, before,
                                    message -> runOnUiThread(() -> {
                                        if (canUpdateScreen() && geminiRunning)
                                            binding.geminiStatus.setText(ready + "/" + targets.size() + " ready · " + errors
                                                    + " failed · Page " + current + "\n" + message);
                                    }), () -> geminiStopRequested);
                            com.tridev.studysaathi.data.content.scanner.GeminiOcrDraft.save(app,page,signature,before,proposed);
                        }
                        completed++;
                        consecutiveFailures = 0;
                    } catch (InterruptedException stop) {
                        Thread.currentThread().interrupt(); break;
                    } catch (Exception error) {
                        failed++;
                        consecutiveFailures++;
                        reason = readableMessage(error, "Gemini could not process this page.");
                        // Preserve successful drafts and continue after an isolated page failure.
                        // Stop on a project-wide quota/auth failure or two consecutive failures.
                        if ((error instanceof com.tridev.studysaathi.data.content.scanner.GeminiChapterOcr.PageFailure
                                && ((com.tridev.studysaathi.data.content.scanner.GeminiChapterOcr.PageFailure) error).pauseChapter)
                                || consecutiveFailures >= 2) break;
                    }
                    final int done = completed, failedCount = failed;
                    runOnUiThread(() -> {
                        if (canUpdateScreen() && geminiRunning)
                            binding.geminiStatus.setText("Prepared " + done + "/" + targets.size() + " · " + failedCount + " failed");
                    });
                }
            } finally {
                final int pending = targets.size() - completed;
                final String summary = completed + "/" + targets.size() + " drafts prepared. "
                        + (pending > 0 ? pending + " pending. " + (failed > 0 ? reason + " " : "")
                        + "Resume to retry only pending pages." : "Review each draft before accepting.");
                runOnUiThread(() -> {
                    if (!canUpdateScreen()) return;
                    geminiRunning = false; savingApproval = false;
                    updateButtons();
                    showMessage(summary);
                    if (targets.size() == 1 && currentGeminiDraft() != null) showGeminiComparison();
                });
            }
        });
    }

    private void showGeminiComparison() {
        if (savingApproval || geminiRunning) return;
        SchoolBookChapterPageEntity page = getCurrentPage();
        com.tridev.studysaathi.data.content.scanner.GeminiOcrDraft draft = currentGeminiDraft();
        if (page == null || draft == null) return;
        boolean applied = page.getRawOcrText().equals(draft.proposed);
        LinearLayout body = ScanDialogs.body(this);
        ScanDialogs.heading(body, "Compare Gemini OCR", "Page " + page.getPageOrder() + " · Check the original scan before accepting.");
        body.addView(ScanDialogs.label(this, "Gemini OCR", 16, true));
        com.tridev.studysaathi.ui.widget.StructuredOcrView enhanced = new com.tridev.studysaathi.ui.widget.StructuredOcrView(this);
        enhanced.setText(draft.proposed);
        enhanced.setSourcePage(page.getPersistentPageImagePath());
        body.addView(enhanced, new LinearLayout.LayoutParams(-1,-2));
        ScanDialogs.divider(body);
        body.addView(ScanDialogs.label(this, "Previous OCR", 16, true));
        TextView original = ScanDialogs.label(this,draft.before,15,false);
        original.setTextIsSelectable(true); body.addView(original);
        androidx.appcompat.app.AlertDialog dialog = ScanDialogs.create(this, body);
        com.google.android.material.button.MaterialButton use = ScanDialogs.button(this, applied ? "Restore Previous OCR" : "Accept Gemini OCR", true);
        com.google.android.material.button.MaterialButton close = ScanDialogs.button(this,"Close",false);
        body.addView(use); body.addView(close);
        use.setOnClickListener(v -> {
            if (savingApproval) return;
            String expected = applied ? draft.proposed : draft.before;
            String next = applied ? draft.before : draft.proposed;
            if (next.trim().isEmpty()) { showMessage("Previous OCR was empty."); return; }
            dialog.dismiss();
            savingApproval = true; updateButtons();
            pageRepository.applyReviewedOcr(chapterRowId,page.getChapterPageRowId(),page.getPersistentPageImagePath(),expected,next,
                    new SchoolBookChapterPageRepository.OperationCallback() {
                        @Override public void onSuccess() {
                            if (!canUpdateScreen()) return;
                            savingApproval = false;
                            page.setRawOcrText(next);
                            showCurrentPage();
                            showMessage(applied ? "Previous OCR restored." : "Gemini OCR accepted. Original scan unchanged.");
                        }
                        @Override public void onError(@NonNull Exception error) {
                            if (!canUpdateScreen()) return;
                            savingApproval = false; updateButtons();
                            showMessage("Page changed or could not be saved. Reopen the page.");
                            loadPages();
                        }
                    });
        });
        close.setOnClickListener(v -> dialog.dismiss());
        ScanDialogs.show(dialog,this);
    }

    @Override protected void onDestroy() {
        if (geminiJob != null) geminiJob.cancel(true);
        geminiWorker.shutdownNow();
        super.onDestroy();
    }

    private void compareOcr() {
        if (currentPageIndex < 0 || currentPageIndex >= pages.size()) return;
        String raw = pages.get(currentPageIndex).getRawOcrText();
        LinearLayout body = ScanDialogs.body(this);
        ScanDialogs.heading(body, "Compare OCR", "Enhanced view does not overwrite the original text.");
        body.addView(ScanDialogs.label(this, "Enhanced OCR", 15, true));
        com.tridev.studysaathi.ui.widget.StructuredOcrView enhanced =
                new com.tridev.studysaathi.ui.widget.StructuredOcrView(this);
        enhanced.setText(raw); enhanced.setSourcePage(pages.get(currentPageIndex).getPersistentPageImagePath()); body.addView(enhanced, new LinearLayout.LayoutParams(-1, -2));
        ScanDialogs.divider(body);
        body.addView(ScanDialogs.label(this, "Raw OCR", 15, true));
        TextView original = ScanDialogs.label(this, raw, 15, false);
        original.setTextIsSelectable(true); body.addView(original, new LinearLayout.LayoutParams(-1, -2));
        androidx.appcompat.app.AlertDialog dialog = ScanDialogs.create(this, body);
        com.google.android.material.button.MaterialButton close = ScanDialogs.button(this, "Close", true);
        body.addView(close); close.setOnClickListener(v -> dialog.dismiss());
        ScanDialogs.show(dialog, this);
    }

    private CharSequence styledOcr(String raw) {
        String formatted = OcrParagraphs.format(raw);
        android.text.SpannableString result = new android.text.SpannableString(formatted);
        int start = 0, index = 0;
        for (String block : formatted.split("\n\n", -1)) {
            int end = start + block.length();
            if (end > start) {
                boolean title = index < 2 && block.length() < 42
                        && !block.matches("(?s).*[।॥:：].*") && !block.matches("^[0-9०-९].*");
                if (title) {
                    result.setSpan(new android.text.style.AlignmentSpan.Standard(android.text.Layout.Alignment.ALIGN_CENTER), start, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    result.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), start, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                } else if (block.matches("(?s)^[0-9०-९]+  .*") || block.endsWith("॥")) {
                    result.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), start, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
            start = end + 2; index++;
        }
        return result;
    }

    private void showPageGrid() {
        if (savingApproval || pages.isEmpty()) return;
        LinearLayout body = ScanDialogs.body(this);
        ScanDialogs.heading(body, "Saved Chapter Pages", chapterTitle);
        body.addView(ScanDialogs.label(this, pages.size() + " saved pages", 16, true));
        body.addView(ScanDialogs.label(this, MaterialStorageSummary.pages(pages).label(), 12, false));
        java.util.Set<String> seen = new java.util.HashSet<>();
        boolean[] warning = new boolean[pages.size()];
        for (int i = 0; i < pages.size(); i++) {
            String normalized = digitizedTextForQuality(pages.get(i).getRawOcrText()).replaceAll("[\\p{Punct}।॥\\s]+", "");
            warning[i] = normalized.length() >= 24 && !seen.add(normalized);
        }
        androidx.appcompat.app.AlertDialog dialog = ScanDialogs.create(this, body);
        com.google.android.material.button.MaterialButton improve = ScanDialogs.button(this, "Improve chapter OCR", false);
        body.addView(improve, new LinearLayout.LayoutParams(-1, -2));
        improve.setOnClickListener(v -> {
            dialog.dismiss();
            new MaterialAlertDialogBuilder(this).setTitle("Improve all chapter pages")
                    .setMessage("Re-read each original scan offline. Review every page before saving; existing text is not automatically replaced.")
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton("Start", (d, w) -> { moveToPage(0); editPageText(true, true); }).show();
        });
        for (int i = 0; i < pages.size(); i++) {
            SchoolBookChapterPageEntity page = pages.get(i);
            final int index = i;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setPadding(0, ScanPageUi.dp(this, 8), 0, ScanPageUi.dp(this, 8));
            android.widget.ImageView thumbnail = new android.widget.ImageView(this);
            thumbnail.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            thumbnail.setContentDescription("Page " + (i + 1));
            row.addView(thumbnail, new LinearLayout.LayoutParams(ScanPageUi.dp(this, 54), ScanPageUi.dp(this, 72)));
            DigitalChapterFiles.EXECUTOR.execute(() -> {
                BitmapFactory.Options opt = new BitmapFactory.Options();
                opt.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(page.getPersistentPageImagePath(), opt);
                opt.inSampleSize = 1;
                while (Math.max(opt.outWidth, opt.outHeight) / opt.inSampleSize > 144) opt.inSampleSize *= 2;
                opt.inJustDecodeBounds = false;
                Bitmap thumb = BitmapFactory.decodeFile(page.getPersistentPageImagePath(), opt);
                runOnUiThread(() -> { if (dialog.isShowing()) thumbnail.setImageBitmap(thumb); else if (thumb != null) thumb.recycle(); });
            });
            LinearLayout info = new LinearLayout(this); info.setOrientation(LinearLayout.VERTICAL);
            info.setPadding(ScanPageUi.dp(this, 8), 0, 0, 0);
            info.addView(ScanDialogs.label(this, "Page " + (i+1), 15, true));
            info.addView(ScanDialogs.label(this, page.getPageTitle(), 12, false));
            info.addView(ScanDialogs.label(this, MaterialStorageSummary.pageLabel(page), 11, false));
            if (warning[i]) {
                TextView flag = ScanDialogs.label(this, "Possible duplicate", 12, true);
                flag.setTextColor(getColor(R.color.ss_primary)); info.addView(flag);
            }
            row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            TextView menu = ScanDialogs.label(this, "⋮", 24, true);
            menu.setGravity(android.view.Gravity.CENTER);
            menu.setContentDescription("Page " + (i+1) + " options");
            row.addView(menu, new LinearLayout.LayoutParams(ScanPageUi.dp(this, 40), ScanPageUi.dp(this, 48)));
            menu.setOnClickListener(v -> {
                androidx.appcompat.widget.PopupMenu popup = new androidx.appcompat.widget.PopupMenu(this, menu);
                popup.getMenu().add("View Page");
                popup.getMenu().add("Replace Page");
                popup.getMenu().add("Delete Page");
                popup.setOnMenuItemClickListener(item -> {
                    dialog.dismiss();
                    if ("View Page".contentEquals(item.getTitle())) moveToPage(index);
                    else if ("Replace Page".contentEquals(item.getTitle())) replaceSavedPage(page);
                    else confirmDeleteSavedPage(page);
                    return true;
                });
                popup.show();
            });
            thumbnail.setOnClickListener(v -> { dialog.dismiss(); moveToPage(index); });
            info.setOnClickListener(v -> { dialog.dismiss(); moveToPage(index); });
            body.addView(row);
            ScanDialogs.divider(body);
        }
        com.google.android.material.button.MaterialButton add = ScanDialogs.button(this, "+ Add Pages", true);
        body.addView(add, new LinearLayout.LayoutParams(-1,-2));
        add.setOnClickListener(v -> { dialog.dismiss(); binding.chapterReviewAddPages.performClick(); });
        com.google.android.material.button.MaterialButton close = ScanDialogs.button(this, "Close", false);
        body.addView(close, new LinearLayout.LayoutParams(-1,-2));
        close.setOnClickListener(v -> dialog.dismiss());
        ScanDialogs.show(dialog, this);
    }

    private void replaceSavedPage(SchoolBookChapterPageEntity page) {
        if (savingApproval) return;
        new com.tridev.studysaathi.data.repository.SchoolBookChapterRepository(this)
                .getChapterByRowId(chapterRowId, new com.tridev.studysaathi.data.repository.SchoolBookChapterRepository.SingleChapterCallback() {
                    @Override public void onSuccess(@Nullable com.tridev.studysaathi.data.local.entity.SchoolBookChapterEntity chapter) {
                        if (chapter == null || !canUpdateScreen()) return;
                        startActivity(BookLearningImportActivity.createChapterIntent(SchoolBookChapterPageReviewActivity.this,
                                chapter.getBookRowId(), chapter).putExtra("replacement_page_id", page.getChapterPageRowId()));
                    }
                    @Override public void onError(@NonNull Exception error) { if (canUpdateScreen()) showMessage("Could not load chapter."); }
                });
    }

    private void confirmDeleteSavedPage(SchoolBookChapterPageEntity page) {
        LinearLayout body = ScanDialogs.body(this);
        ScanDialogs.heading(body, "Delete saved page?", "Page " + page.getPageOrder() + " · " + page.getPageTitle());
        body.addView(ScanDialogs.label(this, "Only this saved page and its OCR text will be removed. Remaining pages will be renumbered.", 14, false));
        androidx.appcompat.app.AlertDialog dialog = ScanDialogs.create(this, body);
        LinearLayout actions = new LinearLayout(this);
        com.google.android.material.button.MaterialButton cancel = ScanDialogs.button(this, "Cancel", false);
        com.google.android.material.button.MaterialButton delete = ScanDialogs.button(this, "Delete Page", true);
        delete.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                com.google.android.material.color.MaterialColors.getColor(delete, com.google.android.material.R.attr.colorError, 0xffb3262a)));
        actions.addView(cancel, new LinearLayout.LayoutParams(0,-2,1));
        actions.addView(delete, new LinearLayout.LayoutParams(0,-2,1));
        body.addView(actions);
        cancel.setOnClickListener(v -> dialog.dismiss());
        delete.setOnClickListener(v -> {
            if (savingApproval) return;
            dialog.dismiss(); savingApproval = true; updateButtons();
            pageRepository.deleteSavedPage(chapterRowId, page.getChapterPageRowId(),
                    new SchoolBookChapterPageRepository.OperationCallback() {
                        @Override public void onSuccess() {
                            if (!canUpdateScreen()) return;
                            savingApproval = false;
                            loadPages();
                            showMessage("Page deleted");
                        }
                        @Override public void onError(@NonNull Exception error) {
                            if (!canUpdateScreen()) return;
                            savingApproval = false; updateButtons();
                            showMessage(readableMessage(error, "Page could not be deleted."));
                        }
                    });
        });
        ScanDialogs.show(dialog, this);
    }

    private static String digitizedTextForQuality(String text) {
        return text.trim().replaceAll("\\s+", " ").toLowerCase(java.util.Locale.ROOT);
    }

    private void editPageText() { editPageText(false, false); }

    private void editPageText(boolean autoReprocess, boolean chapterSequence) {
        SchoolBookChapterPageEntity page = getCurrentPage();
        if (page == null || savingApproval) return;
        android.app.Dialog dialog = new android.app.Dialog(this, R.style.Theme_StudySaathi);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(androidx.core.content.ContextCompat.getColor(this, R.color.ss_surface));
        int pad = ScanPageUi.dp(this, 10);
        root.setPadding(pad, pad, pad, pad);

        com.google.android.material.appbar.MaterialToolbar toolbar =
                new com.google.android.material.appbar.MaterialToolbar(this);
        toolbar.setNavigationIcon(R.drawable.ic_arrow_back);
        toolbar.setTitle("Edit OCR Text");
        toolbar.setTitleTextAppearance(this, R.style.TextAppearance_StudySaathi_Heading);
        toolbar.setNavigationIconTint(androidx.core.content.ContextCompat.getColor(this, R.color.ss_primary));
        toolbar.setNavigationContentDescription(R.string.study_header_back);
        toolbar.setSubtitle("Review and correct scanned text");
        toolbar.setTitleTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.ss_text_primary));
        toolbar.setSubtitleTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.ss_text_secondary));
        android.graphics.drawable.GradientDrawable header = new android.graphics.drawable.GradientDrawable();
        header.setColor(androidx.core.content.ContextCompat.getColor(this, R.color.ss_surface));
        header.setCornerRadius(ScanPageUi.dp(this, 16));
        header.setStroke(ScanPageUi.dp(this, 1), androidx.core.content.ContextCompat.getColor(this, R.color.ss_outline));
        toolbar.setBackground(header);
        android.widget.ImageView existingAvatar = findViewById(R.id.study_header_avatar);
        if (existingAvatar != null && existingAvatar.getDrawable() != null) {
            android.widget.ImageView avatar = new android.widget.ImageView(this);
            android.graphics.drawable.Drawable original = existingAvatar.getDrawable();
            android.graphics.drawable.Drawable.ConstantState state = original.getConstantState();
            if (state != null) avatar.setImageDrawable(state.newDrawable(getResources()).mutate());
            else avatar.setImageResource(R.drawable.ic_study_person);
            avatar.setImageTintList(existingAvatar.getImageTintList());
            avatar.setScaleType(existingAvatar.getScaleType());
            android.graphics.drawable.GradientDrawable avatarShape = new android.graphics.drawable.GradientDrawable();
            avatarShape.setColor(androidx.core.content.ContextCompat.getColor(this, R.color.ss_blue_soft));
            avatarShape.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            avatar.setBackground(avatarShape);
            avatar.setClipToOutline(true);
            avatar.setContentDescription(getString(R.string.study_header_profile));
            int avatarSize = ScanPageUi.dp(this, 40);
            androidx.appcompat.widget.Toolbar.LayoutParams avatarParams =
                    new androidx.appcompat.widget.Toolbar.LayoutParams(avatarSize, avatarSize,
                            android.view.Gravity.END | android.view.Gravity.CENTER_VERTICAL);
            avatarParams.setMarginEnd(pad);
            toolbar.addView(avatar, avatarParams);
        }
        root.addView(toolbar, new LinearLayout.LayoutParams(-1, ScanPageUi.dp(this, 64)));

        TextView pageLabel = ScanDialogs.label(this, "Page " + page.getPageOrder(), 14, true);
        pageLabel.setTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.ss_primary));
        android.graphics.drawable.GradientDrawable badge = new android.graphics.drawable.GradientDrawable();
        badge.setColor(androidx.core.content.ContextCompat.getColor(this, R.color.ss_blue_soft));
        badge.setCornerRadius(ScanPageUi.dp(this, 12));
        pageLabel.setBackground(badge);
        pageLabel.setPadding(pad, pad / 2, pad, pad / 2);
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(-2, -2);
        badgeParams.topMargin = pad; badgeParams.bottomMargin = pad;
        root.addView(pageLabel, badgeParams);

        com.google.android.material.textfield.TextInputLayout titleBox = ocrField("Page title");
        com.google.android.material.textfield.TextInputEditText titleInput =
                new com.google.android.material.textfield.TextInputEditText(titleBox.getContext());
        titleInput.setSingleLine(true);
        titleInput.setText(page.getPageTitle());
        titleInput.setTextSize(17);
        titleBox.addView(titleInput, new LinearLayout.LayoutParams(-1, -2));
        root.addView(titleBox, new LinearLayout.LayoutParams(-1, -2));

        com.google.android.material.textfield.TextInputLayout textBox = ocrField("OCR Text");
        com.google.android.material.textfield.TextInputEditText input =
                new com.google.android.material.textfield.TextInputEditText(textBox.getContext());
        input.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setTextSize(18);
        input.setLineSpacing(ScanPageUi.dp(this, 3), 1f);
        input.setHorizontallyScrolling(false);
        input.setVerticalScrollBarEnabled(true);
        input.setText(DigitalChapterFiles.readableText(page));
        textBox.addView(input, new LinearLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(-1, 0, 1f);
        textParams.topMargin = ScanPageUi.dp(this, 12);
        LinearLayout tools = new LinearLayout(this);
        com.google.android.material.button.MaterialButton reread = ScanDialogs.button(this, "Re-read scan", false);
        com.google.android.material.button.MaterialButton previewButton = ScanDialogs.button(this, "Preview", false);
        tools.addView(reread, new LinearLayout.LayoutParams(0, -2, 1f));
        tools.addView(previewButton, new LinearLayout.LayoutParams(0, -2, 1f));
        com.google.android.material.button.MaterialButton enhanceText = ScanDialogs.button(this, "Improve text", false);
        tools.addView(enhanceText, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(tools, new LinearLayout.LayoutParams(-1, -2));
        root.addView(textBox, textParams);
        android.widget.ScrollView previewScroll = new android.widget.ScrollView(this);
        com.tridev.studysaathi.ui.widget.StructuredOcrView preview = new com.tridev.studysaathi.ui.widget.StructuredOcrView(this);
        previewScroll.addView(preview);
        root.addView(previewScroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        previewScroll.setVisibility(View.GONE);
        enhanceText.setOnClickListener(v -> {
            if (!input.isEnabled() || savingApproval) return;
            String before = input.getText().toString();
            String improved = com.tridev.studysaathi.data.content.structured.StructuredOcr.enhancedText(before);
            if (before.equals(improved)) { showMessage("No safe text improvements found."); return; }
            new MaterialAlertDialogBuilder(this).setTitle("Improve OCR draft")
                    .setMessage("Load paragraph formatting and known spelling fixes into this draft? Saving changes replaces the saved OCR text, but keeps the original scan. Review it before saving.")
                    .setNegativeButton("Keep current", null)
                    .setPositiveButton("Load draft", (d, w) -> {
                        if (!dialog.isShowing() || savingApproval || !input.getText().toString().equals(before)) return;
                        input.setText(improved);
                        preview.setText(improved);
                        previewScroll.setVisibility(View.VISIBLE);
                        textBox.setVisibility(View.GONE);
                        previewButton.setText("Edit text");
                    }).show();
        });
        previewButton.setOnClickListener(v -> {
            boolean opening = previewScroll.getVisibility() != View.VISIBLE;
            if (opening) preview.setText(input.getText());
            previewScroll.setVisibility(opening ? View.VISIBLE : View.GONE);
            textBox.setVisibility(opening ? View.GONE : View.VISIBLE);
            previewButton.setText(opening ? "Edit text" : "Preview");
        });

        LinearLayout actions = new LinearLayout(this);
        com.google.android.material.button.MaterialButton cancel = ScanDialogs.button(this, "Cancel", false);
        com.google.android.material.button.MaterialButton save = ScanDialogs.button(this, "Save changes", true);
        cancel.setCornerRadius(ScanPageUi.dp(this, 14));
        save.setCornerRadius(ScanPageUi.dp(this, 14));
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, ScanPageUi.dp(this, 52), 1f);
        left.rightMargin = pad;
        actions.addView(cancel, left);
        actions.addView(save, new LinearLayout.LayoutParams(0, ScanPageUi.dp(this, 52), 1f));
        LinearLayout.LayoutParams buttons = new LinearLayout.LayoutParams(-1, -2);
        buttons.topMargin = pad;
        root.addView(actions, buttons);
        if (chapterSequence) {
            com.google.android.material.button.MaterialButton skip = ScanDialogs.button(this, "Skip page", false);
            root.addView(skip, new LinearLayout.LayoutParams(-1, -2));
            skip.setOnClickListener(v -> {
                if (savingApproval) return;
                dialog.dismiss();
                advanceOcrReview();
            });
        }
        reread.setOnClickListener(v -> {
            if (savingApproval || !reread.isEnabled()) return;
            String previous = input.getText().toString();
            reread.setEnabled(false);
            save.setEnabled(false);
            input.setEnabled(false);
            reread.setText("Reading…");
            DigitalChapterFiles.EXECUTOR.execute(() -> {
                try {
                    String improved = com.tridev.studysaathi.data.content.scanner.StructuredPageRecognizer
                            .recognizeFile(page.getPersistentPageImagePath());
                    runOnUiThread(() -> {
                        if (!canUpdateScreen() || !dialog.isShowing()) return;
                        reread.setEnabled(true); save.setEnabled(true); input.setEnabled(true);
                        reread.setText("Re-read scan");
                        new MaterialAlertDialogBuilder(this).setTitle("Review new OCR")
                                .setMessage("The original scan and saved text are unchanged. Load the new OCR into the editor to compare, edit and save.")
                                .setNegativeButton("Keep current", null)
                                .setPositiveButton("Load draft", (d, w) -> {
                                    if (!dialog.isShowing() || savingApproval || !input.getText().toString().equals(previous)) return;
                                    input.setText(improved);
                                    preview.setText(improved);
                                    previewScroll.setVisibility(View.VISIBLE);
                                    textBox.setVisibility(View.GONE);
                                    previewButton.setText("Edit text");
                                }).show();
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> {
                        if (!canUpdateScreen() || !dialog.isShowing()) return;
                        reread.setEnabled(true); save.setEnabled(true); input.setEnabled(true);
                        reread.setText("Re-read scan");
                        textBox.setError(readableMessage(error, "Original scan could not be read."));
                    });
                }
            });
        });

        root.setFocusableInTouchMode(true);
        root.requestFocus();
        dialog.setContentView(root);
        cancel.setOnClickListener(v -> dialog.dismiss());
        toolbar.setNavigationOnClickListener(v -> { if (!savingApproval) dialog.dismiss(); });
        save.setOnClickListener(view -> {
            String text = input.getText().toString();
            String title = titleInput.getText().toString().trim();
            if (title.isEmpty()) {
                titleBox.setError(getString(R.string.study_scan_section_title));
                return;
            }
            if (text.trim().isEmpty()) {
                textBox.setError(getString(R.string.study_scan_text_required));
                return;
            }
            titleBox.setError(null);
            textBox.setError(null);
            savingApproval = true;
            updateButtons();
            dialog.setCancelable(false);
            cancel.setEnabled(false);
            save.setEnabled(false);
            titleInput.setEnabled(false);
            input.setEnabled(false);
            pageRepository.updateDigitalText(chapterRowId, page.getChapterPageRowId(), title, text,
                    new SchoolBookChapterPageRepository.OperationCallback() {
                        @Override public void onSuccess() {
                            if (!canUpdateScreen()) return;
                            savingApproval = false;
                            page.setRawOcrText(text);
                            page.setPageTitle(title);
                            dialog.dismiss();
                            showCurrentPage();
                            showMessage(getString(R.string.study_scan_text_saved));
                            if (chapterSequence) advanceOcrReview();
                        }
                        @Override public void onError(@NonNull Exception error) {
                            if (!canUpdateScreen()) return;
                            savingApproval = false;
                            updateButtons();
                            dialog.setCancelable(true);
                            cancel.setEnabled(true);
                            save.setEnabled(true);
                            titleInput.setEnabled(true);
                            input.setEnabled(true);
                            textBox.setError(readableMessage(error, getString(R.string.study_scan_edit_failed)));
                        }
                    });
        });
        dialog.setOnShowListener(d -> {
            android.view.Window window = dialog.getWindow();
            if (window != null) {
                window.setLayout(-1, -1);
                window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                        | android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false);
                androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
                    androidx.core.graphics.Insets safe = insets.getInsets(
                            androidx.core.view.WindowInsetsCompat.Type.systemBars()
                                    | androidx.core.view.WindowInsetsCompat.Type.displayCutout());
                    androidx.core.graphics.Insets ime = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime());
                    v.setPadding(pad + safe.left, pad + safe.top, pad + safe.right,
                            pad + Math.max(safe.bottom, ime.bottom));
                    boolean compactIme = ime.bottom > 0 && getResources().getConfiguration().orientation
                            == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
                    toolbar.setVisibility(compactIme ? View.GONE : View.VISIBLE);
                    pageLabel.setVisibility(compactIme ? View.GONE : View.VISIBLE);
                    return insets;
                });
                androidx.core.view.ViewCompat.requestApplyInsets(root);
            }
        });
        dialog.show();
        if (autoReprocess) reread.performClick();
    }

    private void advanceOcrReview() {
        if (!canUpdateScreen() || savingApproval) return;
        if (currentPageIndex + 1 < pages.size()) {
            moveToPage(currentPageIndex + 1);
            editPageText(true, true);
        } else showMessage("Chapter OCR review finished.");
    }

    private com.google.android.material.textfield.TextInputLayout ocrField(String hint) {
        com.google.android.material.textfield.TextInputLayout box =
                new com.google.android.material.textfield.TextInputLayout(this, null,
                        com.google.android.material.R.attr.textInputOutlinedStyle);
        box.setBoxBackgroundMode(com.google.android.material.textfield.TextInputLayout.BOX_BACKGROUND_OUTLINE);
        float radius = ScanPageUi.dp(this, 10);
        box.setBoxCornerRadii(radius, radius, radius, radius);
        box.setHint(hint);
        return box;
    }

    private void cropDiagram() {
        SchoolBookChapterPageEntity page = getCurrentPage();
        if (page == null || savingApproval) return;
        Bitmap bitmap;
        try {
            File source = DigitalChapterFiles.localScan(this, page.getPersistentPageImagePath());
            bitmap = decodeSampledBitmap(source.getAbsolutePath());
        } catch (IOException missing) {
            bitmap = null;
        }
        if (bitmap == null) {
            showMessage(getString(R.string.study_scan_figure_unavailable));
            return;
        }

        ChapterDiagramCropView cropView = new ChapterDiagramCropView(this, bitmap);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        TextView instruction = new TextView(this);
        instruction.setText(R.string.study_scan_crop_instruction);
        body.addView(instruction);
        body.addView(cropView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                Math.round(320 * getResources().getDisplayMetrics().density)));
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.study_scan_add_figure).setView(body)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    Bitmap crop = cropView.crop();
                    if (crop == null) {
                        instruction.setTextColor(getColor(R.color.ss_primary));
                        return;
                    }
                    dialog.dismiss();
                    Context context = getApplicationContext();
                    DigitalChapterFiles.EXECUTOR.execute(() -> {
                        try {
                            DigitalChapterFiles.saveDiagram(context, page.getPersistentPageImagePath(), crop);
                            runOnUiThread(() -> {
                                if (canUpdateScreen()) showMessage(getString(R.string.study_scan_figure_saved));
                            });
                        } catch (IOException | RuntimeException error) {
                            runOnUiThread(() -> {
                                if (canUpdateScreen()) showMessage(getString(R.string.study_scan_figure_failed));
                            });
                        } finally {
                            crop.recycle();
                        }
                    });
                }));
        dialog.show();
    }

    private void shareDigitalChapter() {
        if (savingApproval) return;
        pageRepository.getApprovedPagesForChapter(chapterRowId,
                new SchoolBookChapterPageRepository.PagesCallback() {
                    @Override public void onSuccess(@NonNull List<SchoolBookChapterPageEntity> approved) {
                        if (!canUpdateScreen()) return;
                        if (approved.isEmpty()) {
                            showMessage(getString(R.string.study_scan_share_requires_approval));
                            return;
                        }
                        exportApprovedChapter(approved);
                    }

                    @Override public void onError(@NonNull Exception error) {
                        if (canUpdateScreen()) showMessage(getString(R.string.study_scan_share_failed));
                    }
                });
    }

    private void exportApprovedChapter(List<SchoolBookChapterPageEntity> approved) {
        Context context = getApplicationContext();
        String title = chapterTitle;
        DigitalChapterFiles.EXECUTOR.execute(() -> {
            try {
                File file = DigitalChapterFiles.export(context, title, approved);
                runOnUiThread(() -> {
                    if (!canUpdateScreen()) return;
                    Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", file);
                    Intent send = new Intent(Intent.ACTION_SEND).setType("text/html");
                    send.putExtra(Intent.EXTRA_SUBJECT, title);
                    send.putExtra(Intent.EXTRA_STREAM, uri);
                    send.setClipData(ClipData.newUri(getContentResolver(), title, uri));
                    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(send, getString(R.string.study_scan_share_chapter)));
                });
            } catch (IOException | RuntimeException error) {
                runOnUiThread(() -> {
                    if (canUpdateScreen()) showMessage(getString(R.string.study_scan_share_failed));
                });
            }
        });
    }

    private void saveCurrentApproval() {
        SchoolBookChapterPageEntity page =
                getCurrentPage();

        if (page == null || savingApproval) {
            return;
        }

        boolean approved =
                binding.chapterPageReviewApprovedCheckBox
                        .isChecked();

        savingApproval = true;
        updateButtons();

        pageRepository.setPageParentApproved(
                page.getChapterPageRowId(),
                approved,
                new SchoolBookChapterPageRepository
                        .OperationCallback() {

                    @Override
                    public void onSuccess() {
                        if (!canUpdateScreen()) {
                            return;
                        }

                        savingApproval = false;
                        page.setParentApproved(approved);
                        updateButtons();

                        showMessage(
                                approved
                                        ? "Page approved for Child Mode."
                                        : "Page removed from Child Mode."
                        );
                    }

                    @Override
                    public void onError(
                            @NonNull Exception exception
                    ) {
                        if (!canUpdateScreen()) {
                            return;
                        }

                        savingApproval = false;

                        binding.chapterPageReviewApprovedCheckBox
                                .setChecked(
                                        page.isParentApproved()
                                );

                        updateButtons();

                        showMessage(
                                readableMessage(
                                        exception,
                                        "Page approval could not be saved."
                                )
                        );
                    }
                }
        );
    }

    private void approveAllPages() {
        if (savingApproval
                || pages.isEmpty()) {
            return;
        }

        for (SchoolBookChapterPageEntity page : pages) {
            if (DigitalChapterFiles.readableText(page).trim().isEmpty()) {
                new MaterialAlertDialogBuilder(this)
                        .setMessage(R.string.study_scan_approve_with_gaps)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.study_scan_confirm_publish,
                                (dialog, which) -> publishPages()).show();
                return;
            }
        }
        publishPages();
    }

    private void publishPages() {
        if (savingApproval || pages.isEmpty()) return;
        savingApproval = true;
        updateButtons();

        binding.chapterPageReviewApproveAllButton
                .setText("Approving All…");

        pageRepository.publishChapter(
                chapterRowId,
                new SchoolBookChapterPageRepository
                        .CountOperationCallback() {

                    @Override
                    public void onSuccess(
                            int updatedPageCount
                    ) {
                        if (!canUpdateScreen()) {
                            return;
                        }

                        for (SchoolBookChapterPageEntity page
                                : pages) {
                            page.setParentApproved(true);
                        }

                        savingApproval = false;

                        binding.chapterPageReviewApproveAllButton
                                .setText(
                                        R.string.study_scan_published
                                );

                        showCurrentPage();
                        updateButtons();

                        showMessage(
                                updatedPageCount
                                        + " pages approved for Child Mode."
                        );
                    }

                    @Override
                    public void onError(
                            @NonNull Exception exception
                    ) {
                        if (!canUpdateScreen()) {
                            return;
                        }

                        savingApproval = false;

                        binding.chapterPageReviewApproveAllButton
                                .setText(
                                        R.string.study_scan_publish
                                );

                        updateButtons();

                        showMessage(
                                readableMessage(
                                        exception,
                                        "All chapter pages could "
                                                + "not be approved."
                                )
                        );
                    }
                }
        );
    }

    private void updateButtons() {
        boolean hasPages = !pages.isEmpty();

        boolean available = hasPages && !savingApproval && !geminiRunning;
        binding.geminiImprovePage.setEnabled(available);
        binding.geminiImproveChapter.setEnabled(available);
        binding.geminiCancel.setVisibility(geminiRunning ? View.VISIBLE : View.GONE);
        binding.chapterReviewEditText.setEnabled(available);
        binding.chapterReviewCompareOcr.setEnabled(available);
        if (!geminiRunning) refreshGeminiStatus();
        binding.chapterReviewManagePages.setEnabled(hasPages && !savingApproval);
        binding.chapterReviewAddPages.setEnabled(!savingApproval);
        binding.chapterPageReviewPreviousButton
                .setEnabled(
                        hasPages
                                && !savingApproval
                                && currentPageIndex > 0
                );

        binding.chapterPageReviewNextButton
                .setEnabled(
                        hasPages
                                && !savingApproval
                                && currentPageIndex
                                < pages.size() - 1
                );

        binding.chapterPageReviewSaveButton
                .setEnabled(
                        hasPages && !savingApproval
                );

        binding.chapterPageReviewApprovedCheckBox
                .setEnabled(
                        hasPages && !savingApproval
                );

        binding.chapterPageReviewApproveAllButton
                .setEnabled(
                        hasPages && !savingApproval
                );

        binding.chapterPageReviewSaveButton
                .setText(
                        savingApproval
                                ? "Saving…"
                                : "Save Approval"
                );
    }

    private void showEmptyState() {
        pages.clear();
        binding.geminiOcrCard.setVisibility(View.GONE);

        binding.chapterPageReviewChapterTitleTextView
                .setText(chapterTitle);

        binding.chapterPageReviewCounterTextView
                .setText("No scanned page drafts found");

        binding.chapterPageReviewSourceCard
                .setVisibility(View.GONE);

        binding.chapterPageReviewMatterCard
                .setVisibility(View.GONE);

        binding.chapterPageReviewApprovedCheckBox
                .setVisibility(View.GONE);

        binding.chapterPageReviewSafetyTextView
                .setText(
                        "Import and approve chapter boundaries "
                                + "before reviewing pages."
                );

        updateButtons();
    }

    private void showLoading(
            boolean loading
    ) {
        binding.chapterPageReviewLoadingIndicator
                .setVisibility(
                        loading
                                ? View.VISIBLE
                                : View.GONE
                );
    }

    private void showPageImage(
            @Nullable String imagePath
    ) {
        com.tridev.studysaathi.ui.ScanPageUi.attach(this, binding.chapterPageReviewImageView, (android.net.Uri) null);
        binding.chapterPageReviewImageView
                .setImageDrawable(null);

        String safePath = safeText(imagePath);

        if (safePath.isEmpty()) {
            binding.chapterPageReviewImageView
                    .setVisibility(View.GONE);
            return;
        }

        File imageFile = new File(safePath);

        if (!imageFile.isFile()) {
            binding.chapterPageReviewImageView
                    .setVisibility(View.GONE);
            return;
        }

        Bitmap bitmap =
                decodeSampledBitmap(
                        imageFile.getAbsolutePath()
                );

        if (bitmap == null) {
            binding.chapterPageReviewImageView
                    .setVisibility(View.GONE);
            return;
        }

        binding.chapterPageReviewImageView
                .setVisibility(View.VISIBLE);

        binding.chapterPageReviewImageView
                .setImageBitmap(bitmap);
        List<android.net.Uri> originals = new ArrayList<>();
        for (SchoolBookChapterPageEntity page : pages) originals.add(com.tridev.studysaathi.ui.ScanPageUi.uri(page.getPersistentPageImagePath()));
        com.tridev.studysaathi.ui.ScanPageUi.attach(this, binding.chapterPageReviewImageView, originals, currentPageIndex, chapterRowId, false);

    }

    @Nullable
    private static Bitmap decodeSampledBitmap(
            @NonNull String imagePath
    ) {
        BitmapFactory.Options bounds =
                new BitmapFactory.Options();

        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(imagePath, bounds);

        if (bounds.outWidth <= 0
                || bounds.outHeight <= 0) {
            return null;
        }

        int sampleSize = 1;
        int largestSide =
                Math.max(
                        bounds.outWidth,
                        bounds.outHeight
                );

        while (largestSide / sampleSize
                > MAX_IMAGE_SIDE) {
            sampleSize *= 2;
        }

        BitmapFactory.Options options =
                new BitmapFactory.Options();

        options.inSampleSize =
                Math.max(sampleSize, 1);

        return BitmapFactory.decodeFile(
                imagePath,
                options
        );
    }

    private static void showOptionalSection(
            @NonNull View heading,
            @NonNull android.widget.TextView contentView,
            @Nullable String content
    ) {
        String safeContent = safeText(content);
        int visibility =
                safeContent.isEmpty()
                        ? View.GONE
                        : View.VISIBLE;

        heading.setVisibility(visibility);
        contentView.setVisibility(visibility);
        contentView.setText(safeContent);
    }

    @NonNull
    private static String createPageMatter(
            @NonNull SchoolBookChapterPageEntity page
    ) {
        ArrayList<String> sections =
                new ArrayList<>();

        addSection(
                sections,
                page.getIntroductionEnglish(),
                page.getIntroductionHindi()
        );

        addSection(
                sections,
                page.getExplanationEnglish(),
                page.getExplanationHindi()
        );

        addSection(
                sections,
                page.getKeyPointsEnglish(),
                page.getKeyPointsHindi()
        );

        addSection(
                sections,
                page.getSummaryEnglish(),
                page.getSummaryHindi()
        );

        if (sections.isEmpty()) {
            String rawOcr =
                    safeText(page.getRawOcrText());

            return rawOcr.isEmpty()
                    ? "No readable matter was extracted from this page."
                    : rawOcr;
        }

        return android.text.TextUtils.join(
                "\n\n",
                sections
        );
    }

    private static void addSection(
            @NonNull List<String> sections,
            @Nullable String english,
            @Nullable String hindi
    ) {
        String combined =
                combineLanguages(
                        english,
                        hindi
                );

        if (!combined.isEmpty()
                && !sections.contains(combined)) {
            sections.add(combined);
        }
    }

    @NonNull
    private static String combineLanguages(
            @Nullable String english,
            @Nullable String hindi
    ) {
        String safeEnglish = safeText(english);
        String safeHindi = safeText(hindi);

        if (safeEnglish.isEmpty()) {
            return safeHindi;
        }

        if (safeHindi.isEmpty()
                || safeHindi.equals(safeEnglish)) {
            return safeEnglish;
        }

        return safeEnglish
                + "\n\n"
                + safeHindi;
    }

    @NonNull
    private static String formatExercises(@Nullable String exercisesJson) {
        return com.tridev.studysaathi.data.content.structured.ExercisePresentation.display(exercisesJson);
    }

    @NonNull
    private static String readablePageType(
            @Nullable String pageType
    ) {
        String value =
                safeText(pageType)
                        .replace('_', ' ');

        if (value.isEmpty()) {
            return "Learning matter";
        }

        return Character.toUpperCase(
                value.charAt(0)
        ) + value.substring(1);
    }

    @Nullable
    private SchoolBookChapterPageEntity getCurrentPage() {
        if (currentPageIndex < 0
                || currentPageIndex >= pages.size()) {
            return null;
        }

        return pages.get(currentPageIndex);
    }

    private boolean canUpdateScreen() {
        return !isFinishing()
                && !isDestroyed()
                && binding != null;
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
    private static String readableMessage(
            @NonNull Exception exception,
            @NonNull String fallback
    ) {
        String message =
                safeText(exception.getMessage());

        return message.isEmpty()
                ? fallback
                : message;
    }

    @NonNull
    private static String firstNonEmpty(
            @Nullable String value,
            @NonNull String fallback
    ) {
        String safeValue = safeText(value);

        return safeValue.isEmpty()
                ? fallback
                : safeValue;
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
