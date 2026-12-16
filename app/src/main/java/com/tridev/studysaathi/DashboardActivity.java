package com.tridev.studysaathi;

import com.tridev.studysaathi.photo.StudyPhotoContract;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.content.res.ColorStateList;

import androidx.appcompat.content.res.AppCompatResources;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.tridev.studysaathi.ui.StudyPageChrome;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.snackbar.Snackbar;
import com.tridev.studysaathi.data.catalog.ChapterCatalog;
import com.tridev.studysaathi.data.local.entity.LessonProgressEntity;
import com.tridev.studysaathi.data.local.entity.StudentProfileEntity;
import com.tridev.studysaathi.data.repository.LessonProgressRepository;
import com.tridev.studysaathi.data.repository.StudentProfileRepository;
import com.tridev.studysaathi.data.repository.SchoolCurriculumProfileRepository;
import com.tridev.studysaathi.data.local.entity.SchoolCurriculumProfileEntity;
import com.tridev.studysaathi.databinding.ActivityDashboardBinding;
import com.tridev.studysaathi.databinding.BottomSheetStudyToolsBinding;
import com.tridev.studysaathi.model.ChapterItem;
import com.tridev.studysaathi.ui.StudyDrawerStyle;
import com.tridev.studysaathi.ui.StudyProfilePhoto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class DashboardActivity extends AppCompatActivity {

    private ActivityDashboardBinding binding;

    private StudentProfileRepository studentProfileRepository;
    private SchoolCurriculumProfileRepository curriculumProfileRepository;
    private LessonProgressRepository lessonProgressRepository;

    private StudentProfileEntity activeStudentProfile;
    private List<StudentProfileEntity> drawerStudents = java.util.Collections.emptyList();
    private boolean switchingStudent;
    private int drawerLoadGeneration;
    private int studentLoadGeneration;

    private static final String PHOTO_PROFILE_ID = "photo_profile_id";
    private static final String PHOTO_PROFILE_CREATED_AT = "photo_profile_created_at";
    private long photoProfileId;
    private long photoProfileCreatedAt;
    private final ActivityResultLauncher<Boolean> photoPicker = registerForActivityResult(
            new StudyPhotoContract(), uri -> {
                if (uri != null && photoProfileId > 0) {
                    StudyProfilePhoto.save(this, photoProfileId, photoProfileCreatedAt, uri);
                }
            });

    public void openProfileDrawer() {
        collapseDrawerSwitchers();
        binding.dashboardRoot.openDrawer(GravityCompat.END);
    }

    public boolean chooseProfilePhoto() {
        if (activeStudentProfile == null) {
            openProfileDrawer();
            return true;
        }
        photoProfileId = activeStudentProfile.getProfileId();
        photoProfileCreatedAt = activeStudentProfile.getCreatedAt();
        photoPicker.launch(StudyPhotoContract.GALLERY);
        return true;
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putLong(PHOTO_PROFILE_ID, photoProfileId);
        outState.putLong(PHOTO_PROFILE_CREATED_AT, photoProfileCreatedAt);
        super.onSaveInstanceState(outState);
    }

    private boolean continueLessonAvailable;

    private String continueSubjectName = "";
    private String continueChapterTitle = "";
    private String continueChapterDescription = "";
    private String continueStudentClass = "";
    private String continueEducationBoard = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityDashboardBinding.inflate(
                getLayoutInflater()
        );

        setContentView(binding.getRoot());

        studentProfileRepository =
                new StudentProfileRepository(this);
        curriculumProfileRepository =
                new SchoolCurriculumProfileRepository(this);

        lessonProgressRepository =
                new LessonProgressRepository(this);

        if (savedInstanceState != null) {
            photoProfileId = savedInstanceState.getLong(PHOTO_PROFILE_ID);
            photoProfileCreatedAt = savedInstanceState.getLong(PHOTO_PROFILE_CREATED_AT);
        }
        StudyDrawerStyle.apply(binding.dashboardRoot, binding.studyMenuDrawerPanel.getRoot());
        StudyDrawerStyle.apply(binding.dashboardRoot, binding.profileDrawerPanel.getRoot());
        bindDrawerBackAction();
        setupClickListeners();
    }

    private void bindDrawerBackAction() {
        DrawerLayout drawer = binding.dashboardRoot;
        OnBackPressedCallback closeDrawer = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                drawer.closeDrawers();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, closeDrawer);
        drawer.addDrawerListener(new DrawerLayout.SimpleDrawerListener() {
            @Override
            public void onDrawerSlide(@NonNull View view, float slideOffset) {
                closeDrawer.setEnabled(drawer.isDrawerVisible(GravityCompat.START)
                        || drawer.isDrawerVisible(GravityCompat.END));
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        com.tridev.studysaathi.ui.ProfileIdentity.leaveParent();

        /*
         * Dashboard पर वापस आने पर active profile को दोबारा load किया
         * जाता है। इससे Settings या Profiles screen में profile बदलने
         * के बाद Dashboard तुरंत नए student की जानकारी दिखाता है।
         */
        collapseDrawerSwitchers();
        loadActiveStudentProfile();
    }

    private void setupClickListeners() {
        binding.buttonContinueLearning.setOnClickListener(view ->
                openContinueLearning()
        );

        binding.buttonSubjects.setOnClickListener(view ->
                openSubjects()
        );

        binding.buttonRevision.setOnClickListener(view ->
                openRevision()
        );

        binding.buttonAskSaathi.setOnClickListener(view ->
                openAskStudySaathi()
        );

        binding.buttonSmartStudyPlan.setOnClickListener(view ->
                openSmartStudyPlan()
        );

        binding.buttonStudyTools.setOnClickListener(view ->
                showStudyToolsBottomSheet()
        );

        binding.buttonQuickDoubtBox.setOnClickListener(view ->
                startActivity(new Intent(this, DoubtBoxActivity.class)));
        binding.buttonQuickFocusTimer.setOnClickListener(view ->
                startActivity(new Intent(this, FocusTimerActivity.class)));
        binding.buttonQuickRevision.setOnClickListener(view ->
                startActivity(new Intent(this, RevisionActivity.class)));
        binding.buttonQuickMockExam.setOnClickListener(view ->
                openTutorPrefill("मेरे current subject और chapter का timed mock test लो। पहले marks और समय बताओ, answers अभी मत दिखाओ।"));
        binding.buttonQuickFlashcards.setOnClickListener(view ->
                openTutorPrefill("मेरे current chapter के concise flashcards विषय और कंटेंट के अनुसार उपयुक्त labels में बनाओ।"));
        binding.buttonQuickMistakes.setOnClickListener(view ->
                startActivity(new Intent(this, MistakeNotebookActivity.class)));
        binding.buttonQuickWhiteboard.setOnClickListener(view ->
                startActivity(new Intent(this, WhiteboardActivity.class)));
        binding.buttonQuickReminders.setOnClickListener(view ->
                startActivity(new Intent(this, ReminderSettingsActivity.class)));
        binding.buttonQuickOffline.setOnClickListener(view ->
                startActivity(new Intent(this, SubjectsActivity.class)));
        binding.buttonQuickTour.setOnClickListener(view -> {
            Intent help = new Intent(this, HelpAboutActivity.class);
            help.putExtra(HelpAboutActivity.EXTRA_MODE, HelpAboutActivity.MODE_STUDENT);
            startActivity(help);
        });
        binding.buttonQuickAchievements.setOnClickListener(view ->
                startActivity(new Intent(this, LearningProgressActivity.class)));
        binding.buttonQuickParentReport.setOnClickListener(view ->
                startActivity(new Intent(this, ParentDashboardActivity.class)));

        binding.cardStudentHelp.setOnClickListener(view -> {
            Intent help = new Intent(this, HelpAboutActivity.class);
            help.putExtra(
                    HelpAboutActivity.EXTRA_MODE,
                    HelpAboutActivity.MODE_STUDENT
            );
            startActivity(help);
        });

        binding.cardDashboardMenu.setOnClickListener(view ->
                binding.dashboardRoot.openDrawer(
                        GravityCompat.START
                )
        );

        binding.profileDrawerPanel.buttonChangeProfilePhoto.setOnClickListener(v -> chooseProfilePhoto());
        binding.profileDrawerPanel.buttonDrawerEditPhoto.setOnClickListener(v -> chooseProfilePhoto());
        binding.profileDrawerPanel.textDrawerProfileName.setOnClickListener(v -> {
            binding.dashboardRoot.closeDrawer(GravityCompat.END);
            startActivity(IdentityProfileActivity.intent(this, false));
        });
        binding.profileDrawerPanel.buttonDrawerSwitchStudent.setOnClickListener(v -> toggleStudentDropdown());
        binding.profileDrawerPanel.buttonDrawerSwitchAccount.setOnClickListener(v -> toggleAccountDropdown());
        setupProfileDrawerActions();
        setupStudyMenuActions();
    }

    private void openTutorPrefill(@NonNull String prompt) {
        Intent intent = new Intent(this, AskStudySaathiActivity.class);
        intent.putExtra(AskStudySaathiActivity.EXTRA_PREFILL_QUESTION, prompt);
        startActivity(intent);
    }

    private void setupStudyMenuActions() {
        binding.studyMenuDrawerPanel.textMenuAppVersion.setText(
                "Study Saathi • Version " + BuildConfig.VERSION_NAME
        );

        binding.studyMenuDrawerPanel.buttonMenuDashboard
                .setOnClickListener(view ->
                        binding.dashboardRoot.closeDrawer(
                                GravityCompat.START
                        )
                );

        binding.studyMenuDrawerPanel.buttonMenuSubjects
                .setOnClickListener(view ->
                        closeStudyMenuAndOpen(
                                SubjectsActivity.class
                        )
                );

        binding.studyMenuDrawerPanel.buttonMenuSmartStudyPlan
                .setOnClickListener(view ->
                        closeStudyMenuAndOpen(
                                SmartStudyPlanActivity.class
                        )
                );

        binding.studyMenuDrawerPanel.buttonMenuRevision
                .setOnClickListener(view ->
                        closeStudyMenuAndOpen(
                                RevisionActivity.class
                        )
                );

        binding.studyMenuDrawerPanel.buttonMenuWeeklyStudy
                .setOnClickListener(view ->
                        closeStudyMenuAndOpen(
                                WeeklyStudyActivity.class
                        )
                );

        binding.studyMenuDrawerPanel.buttonMenuLearningProgress
                .setOnClickListener(view ->
                        closeStudyMenuAndOpen(
                                LearningProgressActivity.class
                        )
                );

        binding.studyMenuDrawerPanel.buttonMenuAskSaathi
                .setOnClickListener(view ->
                        closeStudyMenuAndOpen(
                                AskStudySaathiActivity.class
                        )
                );

        binding.studyMenuDrawerPanel.buttonMenuLearningLab
                .setOnClickListener(view ->
                        closeStudyMenuAndOpen(
                                LearningLabActivity.class
                        )
                );

        binding.studyMenuDrawerPanel.buttonMenuChapterNotes
                .setOnClickListener(view ->
                        closeStudyMenuAndOpen(
                                ChapterNotesActivity.class
                        )
                );

    }

    private void closeStudyMenuAndOpen(
            @NonNull Class<?> destinationActivity
    ) {
        binding.dashboardRoot.closeDrawer(
                GravityCompat.START
        );

        startActivity(
                new Intent(
                        DashboardActivity.this,
                        destinationActivity
                )
        );
    }

    // Class and grade are the same stored field, so never append it twice.
    static String drawerProfileDetails(StudentProfileEntity profile) {
        java.util.ArrayList<String> parts = new java.util.ArrayList<>();
        for (String value : new String[]{profile.getEducationBoard(), profile.getStudentClass(), profile.getStudyMedium()}) {
            if (value != null && !value.trim().isEmpty()) parts.add(value.trim());
        }
        return android.text.TextUtils.join(" • ", parts);
    }

    private int drawerDp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void setDrawerExpanded(MaterialButton button, LinearLayout list, boolean expanded) {
        list.setVisibility(expanded ? View.VISIBLE : View.GONE);
        Drawable arrow = AppCompatResources.getDrawable(this,
                expanded ? R.drawable.ic_cloud_chevron_up : R.drawable.ic_cloud_chevron_down);
        if (arrow != null) {
            arrow = arrow.mutate();
            arrow.setTint(getColor(R.color.ss_text_secondary));
            button.setForeground(new InsetDrawable(arrow, 0, 0, drawerDp(9), 0));
            button.setForegroundGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            button.setPaddingRelative(drawerDp(8), drawerDp(4), drawerDp(32), drawerDp(4));
        }
        button.setSelected(expanded);
    }

    private void collapseDrawerSwitchers() {
        setDrawerExpanded(binding.profileDrawerPanel.buttonDrawerSwitchStudent,
                binding.profileDrawerPanel.listDrawerStudents, false);
        setDrawerExpanded(binding.profileDrawerPanel.buttonDrawerSwitchAccount,
                binding.profileDrawerPanel.listDrawerAccounts, false);
    }

    private void loadDrawerStudents() {
        final int generation = ++drawerLoadGeneration;
        binding.profileDrawerPanel.buttonDrawerSwitchStudent.setEnabled(false);
        studentProfileRepository.getAllProfiles(new StudentProfileRepository.ProfilesCallback() {
            @Override public void onSuccess(@NonNull List<StudentProfileEntity> profiles) {
                if (isFinishing() || isDestroyed() || generation != drawerLoadGeneration) return;
                drawerStudents = profiles;
                MaterialButton button = binding.profileDrawerPanel.buttonDrawerSwitchStudent;
                button.setVisibility(profiles.size() > 1 ? View.VISIBLE : View.GONE);
                button.setEnabled(!switchingStudent);
                if (profiles.size() <= 1) setDrawerExpanded(button, binding.profileDrawerPanel.listDrawerStudents, false);
            }
            @Override public void onError(@NonNull Exception exception) {
                if (isFinishing() || isDestroyed() || generation != drawerLoadGeneration) return;
                drawerStudents = java.util.Collections.emptyList();
                binding.profileDrawerPanel.buttonDrawerSwitchStudent.setVisibility(View.GONE);
                setDrawerExpanded(binding.profileDrawerPanel.buttonDrawerSwitchStudent,
                        binding.profileDrawerPanel.listDrawerStudents, false);
            }
        });
    }

    private void toggleStudentDropdown() {
        if (switchingStudent || drawerStudents.size() <= 1) return;
        LinearLayout list = binding.profileDrawerPanel.listDrawerStudents;
        boolean expand = list.getVisibility() != View.VISIBLE;
        collapseDrawerSwitchers();
        if (!expand) return;
        list.removeAllViews();
        TextView label = new TextView(this);
        label.setText(R.string.drawer_choose_student);
        label.setTextColor(getColor(R.color.ss_text_primary));
        label.setTypeface(null, android.graphics.Typeface.BOLD);
        label.setPadding(drawerDp(6), drawerDp(4), drawerDp(6), drawerDp(3));
        list.addView(label);
        for (StudentProfileEntity student : drawerStudents) {
            boolean selected = activeStudentProfile != null
                    && activeStudentProfile.getProfileId() == student.getProfileId();
            LinearLayout row = drawerChoice(student.getStudentName(), drawerProfileDetails(student),
                    selected, true, R.drawable.ic_study_person);
            StudyProfilePhoto.refreshForProfile(this, (ImageView) row.getChildAt(0), student);
            row.setFocusable(true);
            row.setOnClickListener(v -> {
                collapseDrawerSwitchers();
                if (!selected) activateDrawerStudent(student.getProfileId());
            });
            list.addView(row);
        }
        setDrawerExpanded(binding.profileDrawerPanel.buttonDrawerSwitchStudent, list, true);
    }

    private void activateDrawerStudent(long profileId) {
        if (switchingStudent) return;
        switchingStudent = true;
        ++studentLoadGeneration;
        ++drawerLoadGeneration;
        continueLessonAvailable = false;
        activeStudentProfile = null;
        showLoadingState(true);
        binding.dashboardRoot.closeDrawer(GravityCompat.END);
        binding.profileDrawerPanel.buttonDrawerSwitchStudent.setEnabled(false);
        binding.profileDrawerPanel.buttonDrawerSwitchAccount.setEnabled(false);
        binding.profileDrawerPanel.buttonDrawerEditPhoto.setEnabled(false);
        binding.profileDrawerPanel.buttonChangeProfilePhoto.setEnabled(false);
        studentProfileRepository.activateProfile(profileId, new StudentProfileRepository.OperationCallback() {
            @Override public void onSuccess() {
                if (isFinishing() || isDestroyed()) return;
                binding.profileDrawerPanel.buttonDrawerSwitchAccount.setEnabled(true);
                loadActiveStudentProfile();
            }
            @Override public void onError(@NonNull Exception exception) {
                if (isFinishing() || isDestroyed()) return;
                binding.profileDrawerPanel.buttonDrawerSwitchAccount.setEnabled(true);
                loadActiveStudentProfile();
                Snackbar.make(binding.getRoot(), R.string.student_profile_activation_failed, Snackbar.LENGTH_LONG).show();
            }
        });
    }

    private void toggleAccountDropdown() {
        LinearLayout list = binding.profileDrawerPanel.listDrawerAccounts;
        boolean expand = list.getVisibility() != View.VISIBLE;
        collapseDrawerSwitchers();
        if (!expand) return;
        list.removeAllViews();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            String name = user.getDisplayName();
            if (name == null || name.trim().isEmpty()) name = getString(R.string.cloud_account_default_name);
            String email = user.getEmail();
            LinearLayout current = drawerChoice(name, maskCloudEmail(email), true, false, R.drawable.ic_study_person);
            current.setOnClickListener(v -> collapseDrawerSwitchers());
            list.addView(current);
        } else {
            list.addView(drawerChoice(getString(R.string.drawer_no_account), "", false, false, R.drawable.ic_study_cloud));
        }
        LinearLayout another = drawerChoice(getString(R.string.drawer_use_another_account), "",
                false, false, R.drawable.ic_drawer_switch);
        another.setFocusable(true);
        another.setOnClickListener(v -> {
            collapseDrawerSwitchers();
            binding.dashboardRoot.closeDrawer(GravityCompat.END);
            Intent intent = new Intent(this, CloudAccountActivity.class);
            intent.putExtra(CloudAccountActivity.EXTRA_SWITCH_ACCOUNT, true);
            startActivity(intent);
        });
        list.addView(another);
        setDrawerExpanded(binding.profileDrawerPanel.buttonDrawerSwitchAccount, list, true);
    }

    static String maskCloudEmail(String email) {
        if (email == null || email.isEmpty()) return "";
        int at = email.indexOf('@');
        if (at <= 0) return "•••";
        return email.substring(0, Math.min(3, at)) + "•••" + email.substring(at);
    }

    private LinearLayout drawerChoice(String name, String subtitle, boolean selected,
                                      boolean showSelection, int picture) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(drawerDp(48));
        row.setPadding(drawerDp(6), drawerDp(5), drawerDp(6), drawerDp(5));
        row.setBackgroundResource(selected ? R.drawable.bg_cloud_stat_green : R.drawable.bg_drawer_dropdown);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
        rowParams.bottomMargin = drawerDp(3);
        row.setLayoutParams(rowParams);
        ImageView avatar = new ImageView(this);
        avatar.setImageResource(picture);
        avatar.setImageTintList(ColorStateList.valueOf(getColor(R.color.ss_primary)));
        avatar.setBackgroundResource(R.drawable.bg_drawer_avatar);
        avatar.setClipToOutline(true);
        avatar.setPadding(drawerDp(7), drawerDp(7), drawerDp(7), drawerDp(7));
        row.addView(avatar, new LinearLayout.LayoutParams(drawerDp(38), drawerDp(38)));
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(0, -2, 1);
        labelParams.setMarginStart(drawerDp(7));
        TextView title = new TextView(this);
        title.setText(name);
        title.setTextSize(14);
        title.setTextColor(getColor(R.color.ss_text_primary));
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        labels.addView(title);
        if (!subtitle.isEmpty()) {
            TextView detail = new TextView(this);
            detail.setText(subtitle);
            detail.setTextSize(11);
            detail.setTextColor(getColor(R.color.ss_text_secondary));
            labels.addView(detail);
        }
        row.addView(labels, labelParams);
        if (selected || showSelection) {
            TextView mark = new TextView(this);
            mark.setText(selected ? "✓" : "○");
            mark.setTextColor(getColor(selected ? R.color.ss_success : R.color.ss_text_secondary));
            mark.setTextSize(20);
            mark.setContentDescription(selected ? getString(R.string.drawer_current_selection) : null);
            row.addView(mark);
        }
        row.setSelected(selected);
        return row;
    }

    private void setupProfileDrawerActions() {
        binding.profileDrawerPanel.buttonDrawerStudentMode
                .setOnClickListener(view ->
                        binding.dashboardRoot.closeDrawer(
                                GravityCompat.END
                        )
                );

        binding.profileDrawerPanel.buttonDrawerParentMode
                .setOnClickListener(view ->
                        closeProfileDrawerAndOpen(
                                ParentDashboardActivity.class
                        )
                );

        binding.profileDrawerPanel.buttonDrawerHelp
                .setOnClickListener(view -> {
                    binding.dashboardRoot.closeDrawer(GravityCompat.END);
                    Intent helpIntent = new Intent(
                            DashboardActivity.this,
                            HelpAboutActivity.class
                    );
                    helpIntent.putExtra(
                            HelpAboutActivity.EXTRA_MODE,
                            HelpAboutActivity.MODE_STUDENT
                    );
                    startActivity(helpIntent);
                });

    }

    private void closeProfileDrawerAndOpen(
            @NonNull Class<?> destinationActivity
    ) {
        binding.dashboardRoot.closeDrawer(
                GravityCompat.END
        );

        startActivity(
                new Intent(
                        DashboardActivity.this,
                        destinationActivity
                )
        );
    }

    private void openSmartStudyPlan() {
        Intent planIntent =
                new Intent(
                        DashboardActivity.this,
                        SmartStudyPlanActivity.class
                );

        startActivity(planIntent);
    }

    private void showStudyToolsBottomSheet() {
        BottomSheetStudyToolsBinding toolsBinding =
                BottomSheetStudyToolsBinding.inflate(
                        getLayoutInflater()
                );

        BottomSheetDialog toolsDialog =
                new BottomSheetDialog(this);

        toolsDialog.setContentView(
                toolsBinding.getRoot()
        );

        toolsBinding.cardToolRevisionPlanner
                .setOnClickListener(view -> {
                    toolsDialog.dismiss();
                    openRevision();
                });

        toolsBinding.cardToolChapterNotes
                .setOnClickListener(view -> {
                    toolsDialog.dismiss();

                    startActivity(
                            new Intent(
                                    DashboardActivity.this,
                                    ChapterNotesActivity.class
                            )
                    );
                });

        toolsDialog.show();
    }

    private void loadActiveStudentProfile() {
        final int generation = ++studentLoadGeneration;
        binding.profileDrawerPanel.buttonDrawerSwitchStudent.setEnabled(false);
        continueLessonAvailable = false;
        showLoadingState(true);

        studentProfileRepository.getActiveProfile(
                new StudentProfileRepository.SingleProfileCallback() {
                    @Override
                    public void onSuccess(
                            StudentProfileEntity studentProfile
                    ) {
                        if (isFinishing() || isDestroyed() || generation != studentLoadGeneration) {
                            return;
                        }

                        switchingStudent = false;
                        showLoadingState(false);
                        loadDrawerStudents();

                        if (studentProfile == null) {
                            activeStudentProfile = null;
                            showProfileNotFoundState();
                            return;
                        }

                        activeStudentProfile = studentProfile;

                        showStudentProfile(
                                studentProfile
                        );

                        loadDashboardProgress(
                                studentProfile
                        );
                    }

                    @Override
                    public void onError(
                            @NonNull Exception exception
                    ) {
                        if (isFinishing() || isDestroyed() || generation != studentLoadGeneration) {
                            return;
                        }

                        switchingStudent = false;
                        showLoadingState(false);
                        loadDrawerStudents();
                        activeStudentProfile = null;

                        showProfileNotFoundState();

                        Snackbar.make(
                                binding.getRoot(),
                                R.string.profile_loading_failed,
                                Snackbar.LENGTH_LONG
                        ).show();
                    }
                }
        );
    }

    private void showStudentProfile(
            @NonNull StudentProfileEntity studentProfile
    ) {
        String studentName =
                studentProfile.getStudentName();

        binding.textGreeting.setText(
                getString(
                        R.string.dashboard_greeting_format,
                        studentName
                )
        );

        binding.profileDrawerPanel.buttonChangeProfilePhoto.setEnabled(true);
        binding.studyMenuDrawerPanel.textStudyMenuStudent.setText(studentName);
        binding.profileDrawerPanel.buttonDrawerEditPhoto.setEnabled(true);
        String profileDetails = drawerProfileDetails(studentProfile);
        binding.studyMenuDrawerPanel.textStudyMenuClass.setText(profileDetails);
        StudyPageChrome.apply(this);
        StudyProfilePhoto.refreshForProfile(this, binding.studyMenuDrawerPanel.studyMenuAvatar, studentProfile);
        StudyProfilePhoto.refreshForProfile(this, binding.profileDrawerPanel.imageDrawerProfilePhoto, studentProfile);

        binding.textStudentDetails.setText(
                profileDetails
        );

        binding.textExplanationLanguage.setText(
                getString(
                        R.string.explanation_language_format,
                        studentProfile.getExplanationLanguage()
                )
        );

        binding.profileDrawerPanel.textDrawerProfileInitial
                .setText(
                        getStudentInitial(studentName)
                );

        binding.profileDrawerPanel.textDrawerProfileName
                .setText(studentName);

        binding.profileDrawerPanel.textDrawerProfileDetails
                .setText(profileDetails);

        binding.textStudentSchoolDetails.setVisibility(View.GONE);
        loadStudentSchoolDetails(studentProfile.getProfileId());
        showProgressLoadingState();
    }

    private void loadStudentSchoolDetails(long profileId) {
        curriculumProfileRepository.getCurriculumProfile(
                profileId,
                new SchoolCurriculumProfileRepository.SingleProfileCallback() {
                    @Override
                    public void onSuccess(
                            SchoolCurriculumProfileEntity profile
                    ) {
                        if (isFinishing() || isDestroyed() || activeStudentProfile == null
                                || activeStudentProfile.getProfileId() != profileId) {
                            return;
                        }
                        if (profile == null
                                || profile.getSchoolName().trim().isEmpty()
                                || "School details pending".equalsIgnoreCase(
                                profile.getSchoolName().trim())) {
                            binding.textStudentSchoolDetails.setVisibility(
                                    View.GONE
                            );
                            return;
                        }
                        String details = "🏫 " + profile.getSchoolName();
                        if (!profile.getSchoolCode().trim().isEmpty()) {
                            details += " • Code " + profile.getSchoolCode();
                        }
                        if (!profile.getSection().trim().isEmpty()) {
                            details += " • Section " + profile.getSection();
                        }
                        binding.textStudentSchoolDetails.setText(details);
                        binding.textStudentSchoolDetails.setVisibility(
                                View.VISIBLE
                        );
                        binding.profileDrawerPanel.textDrawerProfileDetails.setText(
                                drawerProfileDetails(activeStudentProfile) + "\n" + details);
                    }

                    @Override
                    public void onError(@NonNull Exception exception) {
                        if (!isFinishing() && !isDestroyed() && activeStudentProfile != null
                                && activeStudentProfile.getProfileId() == profileId) {
                            binding.textStudentSchoolDetails.setVisibility(
                                    View.GONE
                            );
                        }
                    }
                }
        );
    }

    private void loadDashboardProgress(
            @NonNull StudentProfileEntity studentProfile
    ) {
        lessonProgressRepository.getProgressForProfile(
                studentProfile.getProfileId(),
                new LessonProgressRepository.ProgressListCallback() {
                    @Override
                    public void onSuccess(
                            @NonNull List<LessonProgressEntity> progressList
                    ) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }

                        /*
                         * Async result किसी पुराने profile का हो सकता है।
                         * इसलिए result दिखाने से पहले active profile ID
                         * verify की जाती है।
                         */
                        if (activeStudentProfile == null
                                || activeStudentProfile.getProfileId()
                                != studentProfile.getProfileId()) {
                            return;
                        }

                        showDashboardProgress(
                                studentProfile,
                                progressList
                        );
                    }

                    @Override
                    public void onError(
                            @NonNull Exception exception
                    ) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }

                        if (activeStudentProfile == null
                                || activeStudentProfile.getProfileId()
                                != studentProfile.getProfileId()) {
                            return;
                        }

                        showEmptyDashboardProgress(
                                studentProfile
                        );

                        Snackbar.make(
                                binding.getRoot(),
                                R.string.dashboard_progress_load_failed,
                                Snackbar.LENGTH_LONG
                        ).show();
                    }
                }
        );
    }

    private void showDashboardProgress(
            @NonNull StudentProfileEntity studentProfile,
            @NonNull List<LessonProgressEntity> progressList
    ) {
        int completedLessonCount =
                getCompletedLessonCount(progressList);

        int studyStreak =
                calculateStudyStreak(progressList);

        binding.textCompletedLessonsValue.setText(
                String.valueOf(completedLessonCount)
        );

        if (completedLessonCount == 0) {
            binding.textCompletedLessonsDetail.setText(
                    R.string.lessons_done_empty_detail
            );
        } else {
            binding.textCompletedLessonsDetail.setText(
                    getString(
                            R.string.lessons_done_detail_format,
                            completedLessonCount
                    )
            );
        }

        binding.textStreakValue.setText(
                String.valueOf(studyStreak)
        );

        if (studyStreak == 0) {
            binding.textStreakDetail.setText(
                    R.string.streak_empty_detail
            );
        } else {
            binding.textStreakDetail.setText(
                    getString(
                            R.string.streak_detail_format,
                            studyStreak
                    )
            );
        }

        if (completedLessonCount == 0
                || progressList.isEmpty()) {

            showEmptyContinueLearningState(
                    studentProfile
            );

            return;
        }

        binding.textCoachMessage.setText(
                getString(
                        R.string.dashboard_progress_coach_format,
                        studentProfile.getStudentName(),
                        completedLessonCount
                )
        );

        prepareContinueLearning(
                progressList.get(0)
        );
    }

    private int getCompletedLessonCount(
            @NonNull List<LessonProgressEntity> progressList
    ) {
        int completedCount = 0;

        for (LessonProgressEntity lessonProgress
                : progressList) {

            if (lessonProgress.isCompleted()) {
                completedCount++;
            }
        }

        return completedCount;
    }

    private int calculateStudyStreak(
            @NonNull List<LessonProgressEntity> progressList
    ) {
        Set<LocalDate> studyDates =
                new HashSet<>();

        ZoneId currentZone =
                ZoneId.systemDefault();

        for (LessonProgressEntity lessonProgress
                : progressList) {

            if (!lessonProgress.isCompleted()) {
                continue;
            }

            long activityTime =
                    lessonProgress.getCompletedAt() > 0L
                            ? lessonProgress.getCompletedAt()
                            : lessonProgress.getLastStudiedAt();

            if (activityTime <= 0L) {
                continue;
            }

            LocalDate studyDate =
                    Instant.ofEpochMilli(activityTime)
                            .atZone(currentZone)
                            .toLocalDate();

            studyDates.add(studyDate);
        }

        if (studyDates.isEmpty()) {
            return 0;
        }

        LocalDate today =
                LocalDate.now(currentZone);

        LocalDate streakDate;

        if (studyDates.contains(today)) {
            streakDate = today;
        } else if (studyDates.contains(
                today.minusDays(1)
        )) {
            streakDate = today.minusDays(1);
        } else {
            return 0;
        }

        int streakCount = 0;

        while (studyDates.contains(streakDate)) {
            streakCount++;
            streakDate = streakDate.minusDays(1);
        }

        return streakCount;
    }

    private void prepareContinueLearning(
            @NonNull LessonProgressEntity latestProgress
    ) {
        continueEducationBoard =
                latestProgress.getEducationBoard();

        continueStudentClass =
                latestProgress.getStudentClass();

        continueSubjectName =
                latestProgress.getSubjectName();

        List<ChapterItem> subjectChapters =
                ChapterCatalog.getChapters(
                        continueEducationBoard,
                        continueStudentClass,
                        continueSubjectName
                );

        ChapterItem selectedChapter =
                findContinueChapter(
                        subjectChapters,
                        latestProgress
                );

        if (selectedChapter == null) {
            continueChapterTitle =
                    latestProgress.getChapterTitle();

            continueChapterDescription =
                    getString(
                            R.string.continue_learning_default_detail
                    );
        } else {
            continueChapterTitle =
                    selectedChapter.getChapterTitle();

            continueChapterDescription =
                    selectedChapter.getChapterDescription();
        }

        continueLessonAvailable = true;

        binding.buttonContinueLearning.setText(
                R.string.continue_learning_button
        );

        binding.textContinueLearningDetail.setText(
                getString(
                        R.string.continue_learning_detail_format,
                        continueSubjectName,
                        continueChapterTitle
                )
        );
    }

    private ChapterItem findContinueChapter(
            @NonNull List<ChapterItem> subjectChapters,
            @NonNull LessonProgressEntity latestProgress
    ) {
        if (subjectChapters.isEmpty()) {
            return null;
        }

        String completedChapterTitle =
                normalizeText(
                        latestProgress.getChapterTitle()
                );

        for (int index = 0;
             index < subjectChapters.size();
             index++) {

            ChapterItem chapterItem =
                    subjectChapters.get(index);

            if (!normalizeText(
                    chapterItem.getChapterTitle()
            ).equals(completedChapterTitle)) {
                continue;
            }

            if (latestProgress.isCompleted()
                    && index + 1
                    < subjectChapters.size()) {

                return subjectChapters.get(
                        index + 1
                );
            }

            return chapterItem;
        }

        return null;
    }

    private void showProgressLoadingState() {
        continueLessonAvailable = false;

        binding.textCompletedLessonsValue.setText("—");
        binding.textStreakValue.setText("—");

        binding.textCompletedLessonsDetail.setText(
                R.string.dashboard_progress_loading
        );

        binding.textStreakDetail.setText(
                R.string.dashboard_progress_loading
        );

        binding.textContinueLearningDetail.setText(
                R.string.dashboard_progress_loading
        );

        binding.buttonContinueLearning.setText(
                R.string.start_learning
        );
    }

    private void showEmptyDashboardProgress(
            @NonNull StudentProfileEntity studentProfile
    ) {
        binding.textCompletedLessonsValue.setText("0");
        binding.textStreakValue.setText("0");

        binding.textCompletedLessonsDetail.setText(
                R.string.lessons_done_empty_detail
        );

        binding.textStreakDetail.setText(
                R.string.streak_empty_detail
        );

        showEmptyContinueLearningState(
                studentProfile
        );
    }

    private void showEmptyContinueLearningState(
            @NonNull StudentProfileEntity studentProfile
    ) {
        continueLessonAvailable = false;

        continueSubjectName = "";
        continueChapterTitle = "";
        continueChapterDescription = "";
        continueStudentClass = "";
        continueEducationBoard = "";

        binding.buttonContinueLearning.setText(
                R.string.start_learning
        );

        binding.textContinueLearningDetail.setText(
                R.string.continue_learning_default_detail
        );

        binding.textCoachMessage.setText(
                getString(
                        R.string.dashboard_first_lesson_coach_format,
                        studentProfile.getStudentName()
                )
        );
    }

    private void openContinueLearning() {
        if (!continueLessonAvailable) {
            openSubjects();
            return;
        }

        Intent lessonIntent = new Intent(
                DashboardActivity.this,
                LessonActivity.class
        );

        lessonIntent.putExtra(
                LessonActivity.EXTRA_SUBJECT_NAME,
                continueSubjectName
        );

        lessonIntent.putExtra(
                LessonActivity.EXTRA_CHAPTER_TITLE,
                continueChapterTitle
        );

        lessonIntent.putExtra(
                LessonActivity.EXTRA_CHAPTER_DESCRIPTION,
                continueChapterDescription
        );

        lessonIntent.putExtra(
                LessonActivity.EXTRA_STUDENT_CLASS,
                continueStudentClass
        );

        lessonIntent.putExtra(
                LessonActivity.EXTRA_EDUCATION_BOARD,
                continueEducationBoard
        );

        startActivity(lessonIntent);
    }

    private void showProfileNotFoundState() {
        binding.profileDrawerPanel.buttonChangeProfilePhoto.setEnabled(false);
        binding.profileDrawerPanel.buttonDrawerEditPhoto.setEnabled(false);
        binding.profileDrawerPanel.textDrawerProfileName.setText(R.string.study_menu_student_mode);
        binding.profileDrawerPanel.textDrawerProfileDetails.setText(R.string.no_active_profile);
        binding.profileDrawerPanel.textDrawerProfileInitial.setText("S");
        StudyProfilePhoto.refreshForProfile(this, binding.profileDrawerPanel.imageDrawerProfilePhoto, null);
        StudyProfilePhoto.refreshForProfile(this, binding.studyMenuDrawerPanel.studyMenuAvatar, null);
        binding.studyMenuDrawerPanel.textStudyMenuStudent.setText(R.string.study_menu_student_mode);
        binding.studyMenuDrawerPanel.textStudyMenuClass.setText(null);
        continueLessonAvailable = false;

        continueSubjectName = "";
        continueChapterTitle = "";
        continueChapterDescription = "";
        continueStudentClass = "";
        continueEducationBoard = "";

        binding.textGreeting.setText(
                R.string.dashboard_default_greeting
        );

        binding.textStudentDetails.setText(
                R.string.no_active_profile
        );

        binding.textExplanationLanguage.setText(
                R.string.create_profile_to_continue
        );

        binding.textCompletedLessonsValue.setText("0");
        binding.textStreakValue.setText("0");

        binding.textCompletedLessonsDetail.setText(
                R.string.lessons_done_empty_detail
        );

        binding.textStreakDetail.setText(
                R.string.streak_empty_detail
        );

        binding.textContinueLearningDetail.setText(
                R.string.continue_learning_default_detail
        );

        binding.buttonContinueLearning.setText(
                R.string.start_learning
        );

        binding.textCoachMessage.setText(
                R.string.create_profile_to_continue
        );

        Snackbar.make(
                binding.getRoot(),
                R.string.no_active_profile,
                Snackbar.LENGTH_LONG
        ).show();
    }

    private void showLoadingState(boolean loading) {
        binding.progressDashboard.setVisibility(
                loading ? View.VISIBLE : View.GONE
        );

        binding.contentDashboard.setVisibility(
                loading
                        ? View.INVISIBLE
                        : View.VISIBLE
        );
    }

    private void openSubjects() {
        Intent subjectsIntent = new Intent(
                DashboardActivity.this,
                SubjectsActivity.class
        );

        startActivity(subjectsIntent);
    }

    private void openRevision() {
        Intent revisionIntent = new Intent(
                DashboardActivity.this,
                RevisionActivity.class
        );

        startActivity(revisionIntent);
    }

    private void openAskStudySaathi() {
        Intent askSaathiIntent = new Intent(
                DashboardActivity.this,
                AskStudySaathiActivity.class
        );

        startActivity(askSaathiIntent);
    }

    private void openLearningProgress() {
        Intent progressIntent = new Intent(
                DashboardActivity.this,
                LearningProgressActivity.class
        );

        startActivity(progressIntent);
    }

    private void openSettingsCenter() {
        Intent settingsIntent = new Intent(
                DashboardActivity.this,
                SettingsActivity.class
        );

        startActivity(settingsIntent);
    }

    private String getStudentInitial(
            String studentName
    ) {
        if (studentName == null
                || studentName.trim().isEmpty()) {
            return "S";
        }

        return studentName
                .trim()
                .substring(0, 1)
                .toUpperCase(Locale.getDefault());
    }

    @NonNull
    private String normalizeText(
            String value
    ) {
        if (value == null) {
            return "";
        }

        return value
                .trim()
                .toLowerCase(Locale.ROOT);
    }
}
