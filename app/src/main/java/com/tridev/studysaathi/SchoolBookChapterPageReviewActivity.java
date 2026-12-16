package com.tridev.studysaathi;

import android.content.Context;
import android.content.Intent;
import android.content.ClipData;
import android.net.Uri;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.FileProvider;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tridev.studysaathi.data.content.storage.DigitalChapterFiles;
import com.tridev.studysaathi.ui.ChapterDiagramCropView;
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

    private void setupButtons() {
        android.widget.Button addPages = new android.widget.Button(this);
        addPages.setText("+ Add Missing Pages");
        addPages.setAllCaps(false);
        android.view.ViewGroup host = (android.view.ViewGroup) binding.chapterPageReviewSourceCard.getParent();
        if (host instanceof android.widget.LinearLayout) {
            host.addView(addPages, host.indexOfChild(binding.chapterPageReviewSourceCard));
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
        if (reviewResumed && chapterRowId > 0) loadPages();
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

                        currentPageIndex = 0;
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

        showOptionalSection(
                binding.chapterPageReviewExercisesHeadingTextView,
                binding.chapterPageReviewExercisesTextView,
                formatExercises(
                        page.getExercisesJson()
                )
        );

        binding.chapterPageReviewApprovedCheckBox
                .setChecked(page.isParentApproved());

        showPageImage(
                page.getPersistentPageImagePath()
        );

        updateButtons();
    }

    private void showPageGrid() {
        if (savingApproval || pages.isEmpty()) return;
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(16 * getResources().getDisplayMetrics().density);
        body.setPadding(padding, 0, padding, padding);
        scroll.addView(body);

        TextView summary = new TextView(this);
        int flagged = 0;
        java.util.Set<String> seen = new java.util.HashSet<>();
        boolean[] warnings = new boolean[pages.size()];
        for (int index = 0; index < pages.size(); index++) {
            String text = digitizedTextForQuality(pages.get(index).getRawOcrText());
            warnings[index] = text.length() < 24 || !seen.add(text);
            if (warnings[index]) flagged++;
        }
        summary.setText(getString(R.string.study_scan_quality_summary, pages.size(), flagged));
        body.addView(summary);

        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.study_scan_page_grid).setView(scroll)
                .setNegativeButton(android.R.string.cancel, null).create();
        LinearLayout row = null;
        for (int index = 0; index < pages.size(); index++) {
            if (index % 4 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                body.addView(row);
            }
            SchoolBookChapterPageEntity page = pages.get(index);
            android.widget.Button tile = new android.widget.Button(this);
            tile.setText((index + 1) + (warnings[index] ? " !" : ""));
            tile.setSelected(index == currentPageIndex);
            tile.setContentDescription(getString(R.string.study_scan_page_label, index + 1,
                    page.getSourceDocumentPageNumber())
                    + (warnings[index] ? " · " + getString(R.string.study_scan_quality_flag) : ""));
            int target = index;
            tile.setOnClickListener(view -> {
                dialog.dismiss();
                moveToPage(target);
            });
            row.addView(tile, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        }
        dialog.show();
    }

    private static String digitizedTextForQuality(String text) {
        return text.trim().replaceAll("\\s+", " ").toLowerCase(java.util.Locale.ROOT);
    }

    private void editPageText() {
        SchoolBookChapterPageEntity page = getCurrentPage();
        if (page == null || savingApproval) return;
        EditText input = new EditText(this);
        input.setMinLines(5);
        input.setMaxLines(10);
        input.setGravity(android.view.Gravity.TOP);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setText(DigitalChapterFiles.readableText(page));
        EditText titleInput = new EditText(this);
        titleInput.setSingleLine(true);
        titleInput.setHint(R.string.study_scan_section_title);
        titleInput.setText(page.getPageTitle());
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        int inset = Math.round(18 * getResources().getDisplayMetrics().density);
        fields.setPadding(inset, 0, inset, 0);
        fields.addView(titleInput);
        fields.addView(input);
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.study_scan_edit_text)
                .setView(fields)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String text = input.getText().toString().trim();
                    String title = titleInput.getText().toString().trim();
                    if (title.isEmpty()) {
                        titleInput.setError(getString(R.string.study_scan_section_title));
                        return;
                    }
                    if (text.isEmpty()) {
                        input.setError(getString(R.string.study_scan_text_required));
                        return;
                    }
                    dialog.dismiss();
                    savingApproval = true;
                    updateButtons();
                    pageRepository.updateDigitalText(chapterRowId, page.getChapterPageRowId(), title, text,
                            new SchoolBookChapterPageRepository.OperationCallback() {
                                @Override public void onSuccess() {
                                    if (!canUpdateScreen()) return;
                                    savingApproval = false;
                                    page.setRawOcrText(text);
                                    page.setPageTitle(title);
                                    showCurrentPage();
                                    showMessage(getString(R.string.study_scan_text_saved));
                                }
                                @Override public void onError(@NonNull Exception error) {
                                    if (!canUpdateScreen()) return;
                                    savingApproval = false;
                                    updateButtons();
                                    showMessage(readableMessage(error, getString(R.string.study_scan_edit_failed)));
                                }
                            });
                }));
        dialog.show();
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
    private static String formatExercises(
            @Nullable String exercisesJson
    ) {
        String value = safeText(exercisesJson);

        if (value.isEmpty()
                || "[]".equals(value)
                || "{}".equals(value)) {
            return "";
        }

        try {
            if (value.startsWith("[")) {
                return new JSONArray(value)
                        .toString(2);
            }

            if (value.startsWith("{")) {
                return new JSONObject(value)
                        .toString(2);
            }
        } catch (Exception ignored) {
            // Invalid OCR JSON is still shown as readable source text.
        }

        return value;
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
