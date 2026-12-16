package com.tridev.studysaathi;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AdapterView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.tridev.studysaathi.adapter.DoubtHistoryAdapter;
import com.tridev.studysaathi.data.local.entity.DoubtHistoryEntity;
import com.tridev.studysaathi.data.local.entity.StudentProfileEntity;
import com.tridev.studysaathi.data.repository.DoubtHistoryRepository;
import com.tridev.studysaathi.data.repository.StudentProfileRepository;
import com.tridev.studysaathi.databinding.ActivityDoubtHistoryBinding;

import java.util.ArrayList;
import java.util.List;

public class DoubtHistoryActivity
        extends AppCompatActivity {

    private ActivityDoubtHistoryBinding binding;

    private StudentProfileRepository
            studentProfileRepository;

    private DoubtHistoryRepository
            doubtHistoryRepository;

    private DoubtHistoryAdapter
            doubtHistoryAdapter;

    private final List<DoubtHistoryEntity>
            allHistoryItems = new ArrayList<>();

    private final List<String>
            subjectFilterOptions = new ArrayList<>();

    private long activeProfileId = -1L;

    private String activeStudentName = "Student";

    private String selectedSubjectFilter = "";
    private String selectedChapterFilter = "";
    private final List<String> chapterFilterOptions = new ArrayList<>();
    private int historyRequestGeneration;

    private boolean historyOperationInProgress;

    private boolean filterListenersReady;
    private final List<StudentProfileEntity> availableProfiles =
            new ArrayList<>();
    private boolean selectingStudent;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityDoubtHistoryBinding.inflate(
                getLayoutInflater()
        );

        setContentView(binding.getRoot());

        studentProfileRepository =
                new StudentProfileRepository(this);

        doubtHistoryRepository =
                new DoubtHistoryRepository(this);

        setupRecyclerView();
        setupClickListeners();
        setupSearchListener();
    }

    @Override
    protected void onResume() {
        super.onResume();

        loadStudentChoices();
    }

    private void loadStudentChoices() {
        showLoadingState(true);
        studentProfileRepository.getAllProfiles(
                new StudentProfileRepository.ProfilesCallback() {
                    @Override
                    public void onSuccess(
                            @NonNull List<StudentProfileEntity> profiles
                    ) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        availableProfiles.clear();
                        availableProfiles.addAll(profiles);
                        List<String> labels = new ArrayList<>();
                        int activePosition = 0;
                        for (int index = 0; index < profiles.size(); index++) {
                            StudentProfileEntity profile = profiles.get(index);
                            labels.add(getString(R.string.doubt_history_student_format,
                                    profile.getStudentName(), profile.getEducationBoard(),
                                    profile.getStudentClass()));
                            if (profile.getProfileId() == activeProfileId
                                    || (activeProfileId <= 0 && profile.isActive())) {
                                activePosition = index;
                            }
                        }
                        selectingStudent = true;
                        ArrayAdapter<String> studentAdapter = new ArrayAdapter<>(
                                DoubtHistoryActivity.this, R.layout.item_doubt_student_selected, labels);
                        studentAdapter.setDropDownViewResource(R.layout.item_professional_dropdown);
                        binding.spinnerHistoryStudent.setAdapter(studentAdapter);
                        binding.spinnerHistoryStudent.setEnabled(!profiles.isEmpty());
                        binding.spinnerHistoryStudent.setSelection(
                                activePosition,
                                false);
                        selectingStudent = false;
                        binding.spinnerHistoryStudent.setOnItemSelectedListener(
                                new AdapterView.OnItemSelectedListener() {
                                    @Override
                                    public void onItemSelected(
                                            AdapterView<?> parent,
                                            View view,
                                            int position,
                                            long id
                                    ) {
                                        if (!selectingStudent
                                                && position >= 0
                                                && position < availableProfiles.size()
                                                && availableProfiles.get(position).getProfileId() != activeProfileId
                                                && !historyOperationInProgress) {
                                            loadSelectedStudentHistory(
                                                    availableProfiles.get(position));
                                        }
                                    }

                                    @Override
                                    public void onNothingSelected(AdapterView<?> parent) {
                                    }
                                });
                        if (!profiles.isEmpty()) {
                            loadSelectedStudentHistory(
                                    profiles.get(activePosition));
                        } else {
                            showLoadingState(false);
                            showNoProfileState();
                        }
                    }

                    @Override
                    public void onError(@NonNull Exception exception) {
                        showLoadingState(false);
                        showNoProfileState();
                    }
                });
    }

    private void loadSelectedStudentHistory(
            @NonNull StudentProfileEntity profile
    ) {
        if (activeProfileId != profile.getProfileId()) {
            filterListenersReady = false;
            selectedSubjectFilter = "";
            selectedChapterFilter = "";
            binding.editSearchHistory.setText("");
            allHistoryItems.clear();
            doubtHistoryAdapter.submitList(new ArrayList<>());
        }
        activeProfileId = profile.getProfileId();
        activeStudentName = profile.getStudentName();
        showStudentInformation(profile);
        loadProfileHistory(profile.getProfileId());
    }

    private void setupRecyclerView() {
        doubtHistoryAdapter =
                new DoubtHistoryAdapter(
                        new ArrayList<>(),
                        this::openHistoryQuestion,
                        this::confirmDeleteHistory
                );

        binding.recyclerDoubtHistory.setLayoutManager(
                new LinearLayoutManager(this)
        );

        binding.recyclerDoubtHistory.setAdapter(
                doubtHistoryAdapter
        );

        binding.recyclerDoubtHistory.setHasFixedSize(
                false
        );
    }

    private void setupClickListeners() {
        binding.buttonBack.setOnClickListener(view ->
                getOnBackPressedDispatcher().onBackPressed()
        );

        binding.buttonStartAsking.setOnClickListener(view ->
                openAskStudySaathi()
        );

        binding.buttonClearHistory.setOnClickListener(view ->
                confirmClearCompleteHistory()
        );

        binding.buttonClearFilters.setOnClickListener(view ->
                clearHistoryFilters()
        );
    }

    private void setupSearchListener() {
        binding.editSearchHistory.addTextChangedListener(
                new TextWatcher() {
                    @Override
                    public void beforeTextChanged(
                            CharSequence text,
                            int start,
                            int count,
                            int after
                    ) {
                        // No action required.
                    }

                    @Override
                    public void onTextChanged(
                            CharSequence text,
                            int start,
                            int before,
                            int count
                    ) {
                        if (!filterListenersReady
                                || historyOperationInProgress) {
                            return;
                        }

                        applyHistoryFilters();
                    }

                    @Override
                    public void afterTextChanged(
                            Editable editable
                    ) {
                        // No action required.
                    }
                }
        );
    }

    private void showStudentInformation(
            @NonNull StudentProfileEntity studentProfile
    ) {
        binding.textHistoryStudent.setText(R.string.doubt_history_subtitle);
        binding.editSearchHistory.setEnabled(true);
        binding.dropdownHistorySubject.setEnabled(true);
        binding.dropdownHistoryChapter.setEnabled(true);
        binding.buttonStartAsking.setEnabled(true);
    }

    private void loadProfileHistory(long profileId) {
        final int generation = ++historyRequestGeneration;
        filterListenersReady = false;
        showLoadingState(true);
        doubtHistoryRepository.getHistoryForProfile(
                profileId,
                new DoubtHistoryRepository.HistoryListCallback() {
                    @Override
                    public void onSuccess(
                            @NonNull List<DoubtHistoryEntity> historyList
                    ) {
                        if (isFinishing() || isDestroyed() || generation != historyRequestGeneration
                                || profileId != activeProfileId) {
                            return;
                        }

                        historyOperationInProgress = false;

                        allHistoryItems.clear();
                        allHistoryItems.addAll(historyList);

                        setupSubjectFilter();
                        showLoadingState(false);
                        applyHistoryFilters();
                    }

                    @Override
                    public void onError(
                            @NonNull Exception exception
                    ) {
                        if (isFinishing() || isDestroyed() || generation != historyRequestGeneration
                                || profileId != activeProfileId) {
                            return;
                        }

                        historyOperationInProgress = false;

                        allHistoryItems.clear();

                        setupSubjectFilter();
                        showLoadingState(false);
                        applyHistoryFilters();

                        Snackbar.make(
                                binding.getRoot(),
                                R.string.doubt_history_load_failed,
                                Snackbar.LENGTH_LONG
                        ).show();
                    }
                }
        );
    }

    private void setupSubjectFilter() {
        subjectFilterOptions.clear();
        subjectFilterOptions.addAll(DoubtHistoryFilters.subjects(allHistoryItems));
        selectedSubjectFilter = DoubtHistoryFilters.availableSelection(
                subjectFilterOptions, selectedSubjectFilter);
        List<String> labels = new ArrayList<>();
        labels.add(getString(R.string.all_subjects));
        labels.addAll(subjectFilterOptions);
        binding.dropdownHistorySubject.setAdapter(new ArrayAdapter<>(this,
                R.layout.item_professional_dropdown, labels));
        binding.dropdownHistorySubject.setText(selectedSubjectFilter.isEmpty()
                ? labels.get(0) : selectedSubjectFilter, false);
        binding.dropdownHistorySubject.setOnItemClickListener((parent, view, position, id) -> {
            if (!filterListenersReady || historyOperationInProgress) return;
            String next = position == 0 ? "" : subjectFilterOptions.get(position - 1);
            if (!next.equals(selectedSubjectFilter)) selectedChapterFilter = "";
            selectedSubjectFilter = next;
            setupChapterFilter();
            applyHistoryFilters();
        });
        setupChapterFilter();
        filterListenersReady = true;
    }

    private void setupChapterFilter() {
        chapterFilterOptions.clear();
        chapterFilterOptions.addAll(DoubtHistoryFilters.chapters(allHistoryItems, selectedSubjectFilter));
        selectedChapterFilter = DoubtHistoryFilters.availableSelection(
                chapterFilterOptions, selectedChapterFilter);
        List<String> labels = new ArrayList<>();
        labels.add(getString(R.string.doubt_filter_all_chapters));
        labels.addAll(chapterFilterOptions);
        binding.dropdownHistoryChapter.setAdapter(new ArrayAdapter<>(this,
                R.layout.item_professional_dropdown, labels));
        binding.dropdownHistoryChapter.setText(selectedChapterFilter.isEmpty()
                ? labels.get(0) : selectedChapterFilter, false);
        binding.dropdownHistoryChapter.setOnItemClickListener((parent, view, position, id) -> {
            if (!filterListenersReady || historyOperationInProgress) return;
            selectedChapterFilter = position == 0 ? "" : chapterFilterOptions.get(position - 1);
            applyHistoryFilters();
        });
    }

    private void applyHistoryFilters() {
        String search = binding.editSearchHistory.getText() == null ? ""
                : binding.editSearchHistory.getText().toString();
        showFilteredHistoryList(DoubtHistoryFilters.filter(allHistoryItems, activeProfileId,
                selectedSubjectFilter, selectedChapterFilter, search));
    }

    private void showFilteredHistoryList(
            @NonNull List<DoubtHistoryEntity> filteredItems
    ) {
        doubtHistoryAdapter.submitList(
                filteredItems
        );

        int totalHistoryCount =
                allHistoryItems.size();

        int filteredHistoryCount =
                filteredItems.size();

        binding.textFilterResultCount.setText(
                getString(
                        R.string.filter_result_count_format,
                        filteredHistoryCount,
                        totalHistoryCount
                )
        );

        boolean fullHistoryAvailable =
                totalHistoryCount > 0;

        boolean filteredHistoryAvailable =
                filteredHistoryCount > 0;

        boolean filterApplied =
                isHistoryFilterApplied();

        binding.cardHistoryFilters.setVisibility(
                activeProfileId > 0
                        ? View.VISIBLE
                        : View.GONE
        );
        binding.rowHistoryFilterResults.setVisibility(filterApplied ? View.VISIBLE : View.GONE);

        binding.buttonClearHistory.setVisibility(
                fullHistoryAvailable
                        ? View.VISIBLE
                        : View.GONE
        );

        binding.buttonClearHistory.setEnabled(
                fullHistoryAvailable
                        && !historyOperationInProgress
        );

        binding.recyclerDoubtHistory.setVisibility(
                filteredHistoryAvailable
                        ? View.VISIBLE
                        : View.GONE
        );

        binding.cardEmptyDoubtHistory.setVisibility(
                filteredHistoryAvailable
                        ? View.GONE
                        : View.VISIBLE
        );

        if (!fullHistoryAvailable) {
            binding.textEmptyHistoryTitle.setText(
                    R.string.no_doubt_history
            );

            binding.textEmptyHistoryDescription.setText(
                    R.string.no_doubt_history_description
            );

            binding.buttonStartAsking.setVisibility(
                    View.VISIBLE
            );

            return;
        }

        if (filterApplied
                && !filteredHistoryAvailable) {

            binding.textEmptyHistoryTitle.setText(
                    R.string.no_matching_doubts
            );

            binding.textEmptyHistoryDescription.setText(
                    R.string.no_matching_doubts_description
            );

            binding.buttonStartAsking.setVisibility(
                    View.GONE
            );

            return;
        }

        binding.textEmptyHistoryTitle.setText(
                R.string.no_doubt_history
        );

        binding.textEmptyHistoryDescription.setText(
                R.string.no_doubt_history_description
        );

        binding.buttonStartAsking.setVisibility(
                View.VISIBLE
        );
    }

    private boolean isHistoryFilterApplied() {
        String search = binding.editSearchHistory.getText() == null ? ""
                : binding.editSearchHistory.getText().toString().trim();
        return !search.isEmpty() || !selectedSubjectFilter.isEmpty() || !selectedChapterFilter.isEmpty();
    }

    private void clearHistoryFilters() {
        if (historyOperationInProgress) return;
        filterListenersReady = false;
        binding.editSearchHistory.setText("");
        selectedSubjectFilter = "";
        selectedChapterFilter = "";
        setupSubjectFilter();
        applyHistoryFilters();
    }

    private void confirmDeleteHistory(
            @NonNull DoubtHistoryEntity historyItem
    ) {
        if (historyOperationInProgress) {
            return;
        }

        String shortQuestion =
                createShortQuestion(
                        historyItem.getQuestionText()
                );

        new MaterialAlertDialogBuilder(this)
                .setTitle(
                        R.string.delete_doubt_title
                )
                .setMessage(
                        getString(
                                R.string.delete_doubt_message_format,
                                shortQuestion
                        )
                )
                .setNegativeButton(
                        R.string.doubt_action_cancel,
                        null
                )
                .setPositiveButton(
                        R.string.doubt_action_delete,
                        (dialog, which) ->
                                deleteSingleHistory(
                                        historyItem.getHistoryId()
                                )
                )
                .show();
    }

    private void deleteSingleHistory(long historyId) {
        if (historyOperationInProgress) {
            return;
        }

        historyOperationInProgress = true;

        showOperationLoadingState(
                R.string.deleting_saved_doubt
        );

        doubtHistoryRepository.deleteHistoryById(
                historyId,
                new DoubtHistoryRepository.OperationCallback() {
                    @Override
                    public void onSuccess() {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }

                        Snackbar.make(
                                binding.getRoot(),
                                R.string.saved_doubt_deleted,
                                Snackbar.LENGTH_SHORT
                        ).show();

                        reloadCurrentProfileHistory();
                    }

                    @Override
                    public void onError(
                            @NonNull Exception exception
                    ) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }

                        historyOperationInProgress = false;
                        showLoadingState(false);

                        Snackbar.make(
                                binding.getRoot(),
                                R.string.delete_doubt_failed,
                                Snackbar.LENGTH_LONG
                        ).show();
                    }
                }
        );
    }

    private void confirmClearCompleteHistory() {
        if (historyOperationInProgress
                || activeProfileId <= 0L) {
            return;
        }

        final long confirmedProfileId = activeProfileId;
        new MaterialAlertDialogBuilder(this)
                .setTitle(
                        R.string.clear_history_title
                )
                .setMessage(
                        getString(
                                R.string.clear_history_message_format,
                                activeStudentName
                        )
                )
                .setNegativeButton(
                        R.string.doubt_action_cancel,
                        null
                )
                .setPositiveButton(
                        R.string.doubt_action_clear_all,
                        (dialog, which) -> {
                            if (activeProfileId == confirmedProfileId) clearCompleteHistory();
                        }
                )
                .show();
    }

    private void clearCompleteHistory() {
        if (historyOperationInProgress
                || activeProfileId <= 0L) {
            return;
        }

        historyOperationInProgress = true;

        showOperationLoadingState(
                R.string.clearing_doubt_history
        );

        doubtHistoryRepository.deleteHistoryForProfile(
                activeProfileId,
                new DoubtHistoryRepository.OperationCallback() {
                    @Override
                    public void onSuccess() {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }

                        Snackbar.make(
                                binding.getRoot(),
                                R.string.complete_doubt_history_cleared,
                                Snackbar.LENGTH_SHORT
                        ).show();

                        historyOperationInProgress = false;
                        clearHistoryFilters();
                        reloadCurrentProfileHistory();
                    }

                    @Override
                    public void onError(
                            @NonNull Exception exception
                    ) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }

                        historyOperationInProgress = false;
                        showLoadingState(false);

                        Snackbar.make(
                                binding.getRoot(),
                                R.string.clear_doubt_history_failed,
                                Snackbar.LENGTH_LONG
                        ).show();
                    }
                }
        );
    }

    private void reloadCurrentProfileHistory() {
        if (activeProfileId <= 0L) {
            historyOperationInProgress = false;
            showNoProfileState();
            return;
        }

        loadProfileHistory(activeProfileId);
    }

    private void showOperationLoadingState(
            int messageRes
    ) {
        binding.progressDoubtHistory.setVisibility(
                View.VISIBLE
        );

        binding.contentDoubtHistory.setAlpha(0.55f);
        binding.contentDoubtHistory.setEnabled(false);
        binding.spinnerHistoryStudent.setEnabled(false);

        binding.textFilterResultCount.setText(
                messageRes
        );

        binding.buttonClearHistory.setEnabled(
                false
        );

        binding.buttonClearFilters.setEnabled(
                false
        );
    }

    private void showNoProfileState() {
        activeProfileId = -1L;
        activeStudentName = "Student";
        selectedSubjectFilter = "";
        selectedChapterFilter = "";
        ++historyRequestGeneration;
        historyOperationInProgress = false;
        filterListenersReady = false;

        allHistoryItems.clear();
        subjectFilterOptions.clear();
        chapterFilterOptions.clear();
        binding.spinnerHistoryStudent.setEnabled(false);

        binding.textHistoryStudent.setText(
                R.string.create_profile_to_continue
        );

        binding.editSearchHistory.setText("");
        binding.editSearchHistory.setEnabled(false);

        binding.dropdownHistorySubject.setText(
                "",
                false
        );

        binding.dropdownHistorySubject.setEnabled(false);
        binding.dropdownHistoryChapter.setText("", false);
        binding.dropdownHistoryChapter.setEnabled(false);

        binding.buttonClearFilters.setEnabled(
                false
        );

        binding.buttonStartAsking.setEnabled(
                false
        );

        showFilteredHistoryList(
                new ArrayList<>()
        );
    }

    private void openHistoryQuestion(
            @NonNull DoubtHistoryEntity historyItem
    ) {
        if (historyOperationInProgress) {
            return;
        }

        Intent askIntent = new Intent(
                DoubtHistoryActivity.this,
                AskStudySaathiActivity.class
        );

        askIntent.putExtra(
                AskStudySaathiActivity.EXTRA_PREFILL_SUBJECT,
                historyItem.getSubjectName()
        );

        askIntent.putExtra(
                AskStudySaathiActivity.EXTRA_PREFILL_CHAPTER,
                historyItem.getChapterTitle()
        );

        askIntent.putExtra(
                AskStudySaathiActivity.EXTRA_PREFILL_QUESTION,
                historyItem.getQuestionText()
        );

        startActivity(askIntent);
    }

    private void openAskStudySaathi() {
        Intent askIntent = new Intent(
                DoubtHistoryActivity.this,
                AskStudySaathiActivity.class
        );

        startActivity(askIntent);
    }

    @NonNull
    private String createShortQuestion(
            String question
    ) {
        if (question == null
                || question.trim().isEmpty()) {
            return getString(
                    R.string.saved_doubt
            );
        }

        String trimmedQuestion =
                question.trim();

        if (trimmedQuestion.length() <= 90) {
            return trimmedQuestion;
        }

        return trimmedQuestion
                .substring(0, 90)
                .trim()
                + "…";
    }

    private void showLoadingState(boolean loading) {
        binding.progressDoubtHistory.setVisibility(
                loading ? View.VISIBLE : View.GONE
        );

        binding.contentDoubtHistory.setVisibility(
                loading ? View.INVISIBLE : View.VISIBLE
        );

        binding.contentDoubtHistory.setAlpha(1f);
        binding.contentDoubtHistory.setEnabled(true);
        binding.spinnerHistoryStudent.setEnabled(!loading && !availableProfiles.isEmpty());

        binding.buttonClearFilters.setEnabled(
                !loading
        );
    }
}
