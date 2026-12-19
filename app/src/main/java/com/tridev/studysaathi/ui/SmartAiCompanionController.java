package com.tridev.studysaathi.ui;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.text.Editable;
import android.text.TextWatcher;
import com.tridev.studysaathi.overlay.InlineDictation;
import com.tridev.studysaathi.overlay.CompanionVoiceNote;
import com.tridev.studysaathi.overlay.OverlayComposerView;
import com.tridev.studysaathi.overlay.OverlayStudyScope;
import com.tridev.studysaathi.data.ai.SharedAiHistory;
import org.json.JSONObject;
import org.json.JSONException;
import com.tridev.studysaathi.overlay.OverlayBubbleDrawable;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.snackbar.Snackbar;
import com.tridev.studysaathi.AskStudySaathiActivity;
import com.tridev.studysaathi.BackupExportActivity;
import com.tridev.studysaathi.BackupRestoreActivity;
import com.tridev.studysaathi.BookChapterBoundaryReviewActivity;
import com.tridev.studysaathi.BookContentsReviewActivity;
import com.tridev.studysaathi.BookContentsScanActivity;
import com.tridev.studysaathi.BookCoverScanActivity;
import com.tridev.studysaathi.BookLearningImportActivity;
import com.tridev.studysaathi.BookMatchReviewActivity;
import com.tridev.studysaathi.CloudAccountActivity;
import com.tridev.studysaathi.CloudBackupDiagnosticActivity;
import com.tridev.studysaathi.DoubtHistoryActivity;
import com.tridev.studysaathi.MainActivity;
import com.tridev.studysaathi.ManualSchoolBookActivity;
import com.tridev.studysaathi.ManualSchoolBookChapterActivity;
import com.tridev.studysaathi.ParentDashboardActivity;
import com.tridev.studysaathi.R;
import com.tridev.studysaathi.SchoolBookChapterContentEditorActivity;
import com.tridev.studysaathi.SchoolBookChapterPageReviewActivity;
import com.tridev.studysaathi.SchoolCurriculumSetupActivity;
import com.tridev.studysaathi.StudentProfileActivity;
import com.tridev.studysaathi.StudentProfilesActivity;
import com.tridev.studysaathi.UserModeSelectionActivity;
import com.tridev.studysaathi.data.ai.FirebaseStudyTutorClient;
import com.tridev.studysaathi.data.ai.QuestionImageBitmapLoader;
import com.tridev.studysaathi.data.ai.SmartCompanionConversationStore;
import com.tridev.studysaathi.data.ai.SmartTutorAnswerResult;
import com.tridev.studysaathi.data.catalog.DoubtAssistantEngine;
import com.tridev.studysaathi.data.local.entity.DoubtHistoryEntity;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterContentEntity;
import com.tridev.studysaathi.data.local.entity.StudentProfileEntity;
import com.tridev.studysaathi.data.learning.StudentKnowledgeGraphStore;
import com.tridev.studysaathi.data.learning.AdaptiveLearningLevelResolver;
import com.tridev.studysaathi.data.learning.DigitalChapterReference;
import com.tridev.studysaathi.data.learning.LearningStyleMemoryStore;
import com.tridev.studysaathi.data.learning.LearningStylePreference;
import com.tridev.studysaathi.data.learning.StudentMisconceptionDetector;
import com.tridev.studysaathi.data.repository.DoubtHistoryRepository;
import com.tridev.studysaathi.data.repository.SchoolBookChapterContentRepository;
import com.tridev.studysaathi.data.repository.StudentProfileRepository;
import com.tridev.studysaathi.mapper.SchoolBookChapterContentLessonMapper;
import com.tridev.studysaathi.model.LessonContent;
import com.tridev.studysaathi.navigation.ExactSchoolBookLessonContract;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Student-learning screens पर स्थिर, inline और persistent Study Saathi chat।
 */
public final class SmartAiCompanionController {

    public static final String EXTRA_OPEN_INPUT_MODE =
            "extra_open_input_mode";
    public static final String INPUT_MODE_VOICE = "voice";
    public static final String INPUT_MODE_PHOTO = "photo";
    public static final String EXTRA_OPEN_COMPANION = "extra_open_companion";

    private static final int VIEW_TAG_KEY =
            R.id.smartAiCompanionRoot;

    @NonNull
    private static final Map<Activity, CompanionSession> SESSIONS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private SmartAiCompanionController() {
    }

    public static void attach(@NonNull Activity activity) {
        if (!hasAuthenticatedUser()) {
            detach(activity);
            return;
        }

        if (!isStudentLearningScreen(activity)
                || activity.isFinishing()
                || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1
                && activity.isDestroyed())) {
            return;
        }

        View content = activity.findViewById(android.R.id.content);
        if (!(content instanceof FrameLayout)) {
            return;
        }

        if (content.getTag(VIEW_TAG_KEY) != null) {
            CompanionSession existingSession = SESSIONS.get(activity);
            if (existingSession != null) {
                existingSession.refreshFromStore();
            }
            return;
        }

        FrameLayout host = (FrameLayout) content;
        View companion = LayoutInflater.from(activity).inflate(
                R.layout.view_smart_ai_companion,
                host,
                false
        );

        int margin = dp(activity, 6);
        int availableWidth = activity.getResources()
                .getDisplayMetrics().widthPixels - (margin * 2);
        int panelWidth = Math.max(1, Math.min(dp(activity, 440), availableWidth));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        );
        host.addView(companion, params);
        content.setTag(VIEW_TAG_KEY, companion);

        View panel = companion.findViewById(
                R.id.smartAiCompanionPanel
        );
        FrameLayout.LayoutParams panelParams =
                (FrameLayout.LayoutParams) panel.getLayoutParams();
        panelParams.width = panelWidth;
        panelParams.gravity = Gravity.END | Gravity.BOTTOM;
        panel.setLayoutParams(panelParams);

        MaterialCardView companionCard = companion.findViewById(
                R.id.cardSmartAiCompanion
        );
        int screenHeight = activity.getResources()
                .getDisplayMetrics().heightPixels;
        ViewGroup.LayoutParams cardParams = companionCard.getLayoutParams();
        cardParams.height = Math.min(
                dp(activity, 720),
                Math.round(screenHeight * 0.84f)
        );
        companionCard.setLayoutParams(cardParams);

        CompanionSession session = new CompanionSession(
                activity,
                companion
        );
        SESSIONS.put(activity, session);
        session.start();

        if (activity instanceof AppCompatActivity) {
            SmartAiCompanionInputFragment.ensureAttached(
                    (AppCompatActivity) activity
            );
        }
    }

    static void deliverDocument(Activity activity, android.net.Uri uri) {
        CompanionSession session = SESSIONS.get(activity);
        if (session != null) session.readDocument(uri);
    }

    static void resumeInlineVoice(Activity activity) {
        CompanionSession session = SESSIONS.get(activity);
        if (session != null && session.card.getVisibility() == View.VISIBLE) session.launchVoice();
    }

    public static void detach(@NonNull Activity activity) {
        CompanionSession session = SESSIONS.remove(activity);
        if (session != null) {
            session.close();
        }

        View content = activity.findViewById(android.R.id.content);
        if (!(content instanceof FrameLayout)) {
            return;
        }

        Object tagged = content.getTag(VIEW_TAG_KEY);
        if (tagged instanceof View) {
            ((FrameLayout) content).removeView((View) tagged);
        }
        content.setTag(VIEW_TAG_KEY, null);
    }

    static void deliverVoiceQuestion(
            @NonNull Activity activity,
            @NonNull String spokenQuestion
    ) {
        CompanionSession session = SESSIONS.get(activity);
        if (session != null) {
            session.submitQuestion(spokenQuestion, null);
        }
    }

    static void deliverQuestionPhoto(
            @NonNull Activity activity,
            @NonNull Uri imageUri
    ) {
        CompanionSession session = SESSIONS.get(activity);
        if (session != null) {
            session.submitPhoto(imageUri);
        }
    }

    static void deliverCameraBitmap(
            @NonNull Activity activity,
            @NonNull Bitmap bitmap
    ) {
        CompanionSession session = SESSIONS.get(activity);
        if (session != null) {
            session.attachCameraBitmap(bitmap);
        } else if (!bitmap.isRecycled()) {
            bitmap.recycle();
        }
    }

    private static final class CompanionSession {

        @NonNull
        private final Activity activity;
        @NonNull
        private final View companion;
        @NonNull
        private final MaterialCardView card;
        @NonNull
        private final View panel;
        @NonNull
        private final View dismissArea;
        @NonNull
        private final EditText questionInput;
        private final OverlayComposerView composer;
        private final CompanionVoiceNote voiceNote;
        private final StudyChatControls.Attachments attachments;
        private final StudyChatControls.PhotoPreview photoPreview;
        private final com.tridev.studysaathi.ui.widget.StructuredOcrAttachmentPreview documentPreview;
        private InlineDictation dictation;
        private String voiceDraft = "";
        @NonNull
        private final LinearLayout conversationContainer;
        @NonNull
        private final NestedScrollView conversationScroll;
        @NonNull
        private final TextView welcomeText;
        @NonNull
        private final TextView statusText;
        @NonNull
        private final TextView aiButton;
        @NonNull
        private final FirebaseStudyTutorClient tutorClient;
        @NonNull
        private final SmartCompanionConversationStore conversationStore;
        @NonNull
        private final DoubtHistoryRepository doubtHistoryRepository;
        @NonNull
        private final QuestionImageBitmapLoader imageLoader;
        @NonNull
        private final List<SmartCompanionConversationStore.Turn> turns =
                new ArrayList<>();

        @Nullable
        private StudentProfileEntity profile;
        private boolean profileContextInvalid;
        private boolean profileLoading;

        private OverlayStudyScope.Selection selectedHistoryScope;
        private String sharedSessionId = java.util.UUID.randomUUID().toString();
        private SharedAiHistory historyStore() { return new SharedAiHistory(activity); }
        private long exactSubjectId() {
            return selectedHistoryScope != null ? selectedHistoryScope.subjectId :
                    firstPositiveLongExtra(activity, "extra_subject_row_id", "extra_school_subject_row_id");
        }
        private OverlayStudyScope.Selection pageScope() {
            return new OverlayStudyScope.Selection(profile == null ? 0 : profile.getProfileId(),
                    exactSubjectId(), subjectName.isEmpty() ? "General Studies" : subjectName, exactChapterId(), chapterTitle);
        }
        private String memoryScope(long profileId) {
            return com.tridev.studysaathi.data.ai.ConversationScopeKey.of(profileId,
                    exactSubjectId(), subjectName, exactChapterId(), chapterTitle);
        }
        @Nullable
        private LessonContent approvedLessonContent;
        @Nullable
        private ObjectAnimator pulseAnimator;
        @Nullable
        private Bitmap pendingQuestionImage;
        private com.tridev.studysaathi.overlay.OverlayDocumentText pendingDocument;
        private final java.util.concurrent.ExecutorService documentReader =
                java.util.concurrent.Executors.newSingleThreadExecutor();

        private void readDocument(android.net.Uri uri) {
            documentReader.execute(() -> {
                try {
                    com.tridev.studysaathi.overlay.OverlayDocumentText document =
                            com.tridev.studysaathi.overlay.OverlayDocumentText.read(activity.getContentResolver(), uri);
                    activity.runOnUiThread(() -> {
                        if (closed) return;
                        clearComposerAttachment();
                        pendingDocument = document;
                        statusText.setText(document.name);
                        statusText.setVisibility(View.VISIBLE);
                        refreshComposer();
                    });
                } catch (Exception error) {
                    activity.runOnUiThread(() -> {
                        if (closed) return;
                        statusText.setText("फ़ाइल का टेक्स्ट नहीं पढ़ा जा सका।");
                        statusText.setVisibility(View.VISIBLE);
                    });
                }
            });
        }

        @NonNull
        private String subjectName;
        @NonNull
        private String chapterTitle;

        private boolean requestInProgress;
        private boolean closed;
        private int normalPanelWidth;
        private int normalCardHeight;
        private int preferredCardHeight;
        private int keyboardInset;
        private boolean attachmentMenuVisible;
        private boolean maximized;
        private float dragDownRawX;
        private float dragDownRawY;
        private float dragStartX;
        private float dragStartY;
        private int resizeStartWidth;
        private int resizeStartHeight;
        private float resizeDownRawX;
        private float resizeDownRawY;
        private int resizeCorner;

        private CompanionSession(
                @NonNull Activity activity,
                @NonNull View companion
        ) {
            this.activity = activity;
            this.companion = companion;
            card = companion.findViewById(R.id.cardSmartAiCompanion);
            panel = companion.findViewById(R.id.smartAiCompanionPanel);
            dismissArea = companion.findViewById(
                    R.id.smartAiDismissArea
            );
            questionInput = new EditText(activity);
            composer = new OverlayComposerView(activity, questionInput);
            LinearLayout composerHost = companion.findViewById(R.id.smartAiComposerHost);
            voiceNote = new CompanionVoiceNote(activity, composer, this::submitVoiceNote, this::showComposerError);
            attachments = new StudyChatControls.Attachments(composer.attach,
                    () -> launchQuestionPhoto(true), () -> launchQuestionPhoto(false),
                    this::chooseDocument, () -> {
                        if (!requestInProgress && profile != null) voiceNote.start();
                    }, this::clearComposerAttachment);
            photoPreview = new StudyChatControls.PhotoPreview(activity, this::clearComposerAttachment);
            composerHost.addView(photoPreview);
            documentPreview = new com.tridev.studysaathi.ui.widget.StructuredOcrAttachmentPreview(activity);
            composerHost.addView(documentPreview);
            composerHost.addView(attachments);
            composerHost.addView(composer);
            composerHost.addView(voiceNote.view());
            attachments.setVisibilityListener(visible -> {
                attachmentMenuVisible = visible;
                fitCardToViewport();
            });
            conversationContainer = companion.findViewById(
                    R.id.containerSmartAiConversation
            );
            conversationScroll = companion.findViewById(
                    R.id.scrollSmartAiConversation
            );
            welcomeText = companion.findViewById(
                    R.id.textSmartAiWelcome
            );
            statusText = companion.findViewById(
                    R.id.textSmartAiStatus
            );
            aiButton = companion.findViewById(
                    R.id.buttonSmartAiCompanion
            );
            tutorClient = new FirebaseStudyTutorClient(activity);
            conversationStore =
                    new SmartCompanionConversationStore(activity);
            doubtHistoryRepository =
                    new DoubtHistoryRepository(activity);
            imageLoader = new QuestionImageBitmapLoader(activity);
            subjectName = firstNonEmptyExtra(
                    activity,
                    AskStudySaathiActivity.EXTRA_PREFILL_SUBJECT,
                    "extra_lesson_subject_name",
                    "extra_subject_name",
                    "extra_practice_subject_name",
                    "subject_name"
            );
            chapterTitle = firstNonEmptyExtra(
                    activity,
                    AskStudySaathiActivity.EXTRA_PREFILL_CHAPTER,
                    "extra_reader_chapter_title",
                    "extra_lesson_chapter_title",
                    "extra_chapter_title",
                    "extra_practice_chapter_title",
                    "chapter_title"
            );
        }

        private void start() {
            TextView contextText = companion.findViewById(
                    R.id.textSmartAiContext
            );
            contextText.setText(activity.getString(
                    R.string.smart_companion_context_format,
                    resolvePageContext(activity)
            ));

            aiButton.setOnClickListener(view -> toggleCard());
            dismissArea.setOnClickListener(view -> collapseCard());
            composer.send.setOnClickListener(view -> {
                finishDictation(false);
                submitComposerQuestion();
            });
            composer.microphone.setOnClickListener(view -> launchVoice());
            composer.attach.setOnClickListener(view -> {
                hideComposerKeyboard();
                attachments.toggle(pendingQuestionImage != null || pendingDocument != null);
            });
            composer.cancel.setOnClickListener(view -> finishDictation(true));
            composer.stop.setOnClickListener(view -> {
                if (dictation != null) dictation.stop();
            });
            questionInput.setOnClickListener(view -> attachments.close());
            questionInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence text, int start, int before, int count) { refreshComposer(); }
                @Override public void afterTextChanged(Editable text) {}
            });
            companion.findViewById(R.id.buttonSmartAiFont).setOnClickListener(view ->
                    StudyChatControls.showTextSize(view, this::refreshChatSize));
            companion.findViewById(R.id.buttonSmartAiMinimize).setOnClickListener(view -> collapseCard());
            companion.findViewById(R.id.buttonSmartAiClose).setOnClickListener(view -> collapseCard());
            refreshChatSize();
            companion.findViewById(R.id.buttonSmartAiSimpler)
                    .setOnClickListener(view ->
                            submitFollowUp(
                                    "पिछले उत्तर को और आसान भाषा में समझाओ।"
                            ));
            companion.findViewById(R.id.buttonSmartAiExample)
                    .setOnClickListener(view ->
                            submitFollowUp(
                                    "पिछले उत्तर का एक आसान रोज़मर्रा का उदाहरण दो।"
                            ));
            companion.findViewById(R.id.buttonSmartAiVisual)
                    .setOnClickListener(view ->
                            submitFollowUp(
                                    "पिछले उत्तर को एक सरल text diagram या step-by-step चित्र जैसी रचना से समझाओ।"
                            ));
            companion.findViewById(R.id.buttonSmartAiQuiz)
                    .setOnClickListener(view ->
                            submitFollowUp(
                                    "पिछले विषय पर विद्यार्थी की वर्तमान कक्षा के अनुसार एक छोटा सवाल पूछो। अभी उसका उत्तर मत बताना।"
                            ));
            companion.findViewById(R.id.buttonSmartAiMenu)
                    .setOnClickListener(view -> showScopedHistory());

            questionInput.setOnEditorActionListener(
                    (view, actionId, event) -> {
                        if (actionId != EditorInfo.IME_ACTION_SEND) {
                            return false;
                        }
                        finishDictation(false);
                        submitComposerQuestion();
                        return true;
                    }
            );

            startPulse();
            installMovableResizableWindow();
            showStatus(R.string.smart_companion_profile_loading);
            loadProfile();
            if (activity.getIntent().getBooleanExtra(EXTRA_OPEN_COMPANION, false)) {
                activity.getIntent().removeExtra(EXTRA_OPEN_COMPANION);
                card.post(this::toggleCard);
            }
        }

        private void installMovableResizableWindow() {
            FrameLayout.LayoutParams panelParams =
                    (FrameLayout.LayoutParams) panel.getLayoutParams();
            normalPanelWidth = panelParams.width;
            normalCardHeight = card.getLayoutParams().height;
            preferredCardHeight = normalCardHeight;
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(companion, (view, insets) -> {
                int ime = insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())
                        ? insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime()).bottom : 0;
                View parent = (View) companion.getParent();
                keyboardInset = StudyScreenLayout.remainingImeInset(ime,
                        parent == null ? 0 : parent.getPaddingBottom());
                view.setPadding(0, 0, 0, keyboardInset);
                if (keyboardInset > 0) panel.setTranslationY(0f);
                fitCardToViewport();
                return insets;
            });
            companion.addOnLayoutChangeListener((view, left, top, right, bottom,
                    oldLeft, oldTop, oldRight, oldBottom) -> fitCardToViewport());
            androidx.core.view.ViewCompat.requestApplyInsets(companion);

            addCornerHint("⌜", Gravity.START | Gravity.TOP);
            addCornerHint("⌝", Gravity.END | Gravity.TOP);
            addCornerHint("⌞", Gravity.START | Gravity.BOTTOM);
            addCornerHint("⌟", Gravity.END | Gravity.BOTTOM);

            View header = companion.findViewById(R.id.smartAiDragHeader);
            header.setOnTouchListener((view, event) -> handleDrag(event));
            header.setOnLongClickListener(view -> {
                toggleMaximize();
                return true;
            });
            card.setOnTouchListener((view, event) -> handleCornerResize(event));


        }

        private void addCornerHint(@NonNull String symbol, int gravity) {
            TextView hint = new TextView(activity);
            hint.setText(symbol);
            hint.setTextSize(18f);
            hint.setAlpha(0.28f);
            hint.setTextColor(activity.getColor(R.color.ss_primary));
            hint.setGravity(Gravity.CENTER);
            hint.setClickable(false);
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                    dp(activity, 30), dp(activity, 30), gravity);
            card.addView(hint, params);
        }

        private boolean handleDrag(@NonNull MotionEvent event) {
            if (maximized) return false;
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                dragDownRawX = event.getRawX();
                dragDownRawY = event.getRawY();
                dragStartX = panel.getTranslationX();
                dragStartY = panel.getTranslationY();
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                float nextX = dragStartX + event.getRawX() - dragDownRawX;
                float nextY = dragStartY + event.getRawY() - dragDownRawY;
                float maxX = Math.max(0f, companion.getWidth() - panel.getWidth());
                float maxY = Math.max(0f, companion.getHeight() - panel.getHeight());
                panel.setTranslationX(Math.max(-maxX, Math.min(maxX, nextX)));
                panel.setTranslationY(Math.max(-maxY, Math.min(maxY, nextY)));
                return true;
            }
            return event.getActionMasked() == MotionEvent.ACTION_UP;
        }

        private void fitCardToViewport() {
            if (companion.getHeight() == 0 || card.getVisibility() != View.VISIBLE) return;
            int available = StudyScreenLayout.availableCompanionHeight(
                    companion.getHeight(), keyboardInset, dp(activity, 18));
            int height = Math.min(available, maximized ? available : preferredCardHeight);
            ViewGroup.LayoutParams params = card.getLayoutParams();
            if (params.height != height) {
                params.height = height;
                card.setLayoutParams(params);
            }
            View quickActions = companion.findViewById(R.id.smartAiQuickActions);
            quickActions.setVisibility(attachmentMenuVisible || available < dp(activity, 330)
                    ? View.GONE : View.VISIBLE);
        }

        private boolean handleCornerResize(@NonNull MotionEvent event) {
            int edge = dp(activity, 34);
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                boolean left = event.getX() <= edge;
                boolean right = event.getX() >= card.getWidth() - edge;
                boolean top = event.getY() <= edge;
                boolean bottom = event.getY() >= card.getHeight() - edge;
                if (!(left || right) || !(top || bottom) || maximized) return false;
                resizeCorner = (left ? 1 : 2) | (top ? 4 : 8);
                resizeDownRawX = event.getRawX();
                resizeDownRawY = event.getRawY();
                resizeStartWidth = panel.getWidth();
                resizeStartHeight = card.getHeight();
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_MOVE && resizeCorner != 0) {
                float dx = event.getRawX() - resizeDownRawX;
                float dy = event.getRawY() - resizeDownRawY;
                int width = resizeStartWidth + ((resizeCorner & 1) != 0 ? Math.round(-dx) : Math.round(dx));
                int height = resizeStartHeight + ((resizeCorner & 4) != 0 ? Math.round(-dy) : Math.round(dy));
                int availableWidth = Math.max(1, companion.getWidth() - dp(activity, 12));
                width = Math.min(availableWidth, Math.max(dp(activity, 280), width));
                preferredCardHeight = Math.max(dp(activity, 260), height);
                ViewGroup.LayoutParams panelParams = panel.getLayoutParams();
                panelParams.width = width;
                panel.setLayoutParams(panelParams);
                fitCardToViewport();
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_UP
                    || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                boolean handled = resizeCorner != 0;
                resizeCorner = 0;
                return handled;
            }
            return resizeCorner != 0;
        }

        private void toggleMaximize() {
            ViewGroup.LayoutParams panelParams = panel.getLayoutParams();
            ViewGroup.LayoutParams cardParams = card.getLayoutParams();
            if (!maximized) {
                normalPanelWidth = panel.getWidth();
                normalCardHeight = preferredCardHeight;
                panelParams.width = companion.getWidth() - dp(activity, 12);
                cardParams.height = companion.getHeight() - dp(activity, 72);
                panel.setTranslationX(0f);
                panel.setTranslationY(0f);
            } else {
                panelParams.width = normalPanelWidth;
                preferredCardHeight = normalCardHeight;
            }
            panel.setLayoutParams(panelParams);
            card.setLayoutParams(cardParams);
            maximized = !maximized;
            fitCardToViewport();
        }

        private void showCompanionMenu() {
            View anchor = companion.findViewById(R.id.buttonSmartAiMenu);
            if (anchor == null) anchor = card;
            androidx.appcompat.widget.PopupMenu menu = new androidx.appcompat.widget.PopupMenu(activity, anchor);
            menu.getMenu().add("नई बातचीत शुरू करें").setOnMenuItemClickListener(item -> {
                clearConversation(); return true;
            });
            menu.getMenu().add("Chat History").setOnMenuItemClickListener(item -> {
                showScopedHistory(); return true;
            });
            menu.getMenu().add(maximized ? "सामान्य आकार" : "पूरी स्क्रीन में फैलाएँ")
                    .setOnMenuItemClickListener(item -> { toggleMaximize(); return true; });
            menu.getMenu().add("Appearance Settings").setOnMenuItemClickListener(item -> {
                StudyChatControls.showTextSize(card, this::refreshChatSize); return true;
            });
            menu.getMenu().add("AI छोटा करें").setOnMenuItemClickListener(item -> {
                collapseCard(); return true;
            });
            menu.show();
        }

        private void showScopedHistory() {
            if (profile == null || profileLoading || requestInProgress || chapterLoading) return;
            long owner = profile.getProfileId();
            LinearLayout content = new LinearLayout(activity);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setPadding(dp(activity, 10), dp(activity, 8), dp(activity, 10), dp(activity, 8));
            android.graphics.drawable.GradientDrawable background = new android.graphics.drawable.GradientDrawable();
            background.setColor(0xfff8fbff); background.setCornerRadius(dp(activity, 18)); background.setStroke(dp(activity, 1), 0xffbcd0ec);
            content.setBackground(background);
            android.widget.PopupWindow popup = new android.widget.PopupWindow(content,
                    Math.min(card.getWidth(), dp(activity, 340)), Math.min(card.getHeight(), dp(activity, 540)), true);
            popup.setBackgroundDrawable(background); popup.setOutsideTouchable(true); popup.setElevation(dp(activity, 12));
            LinearLayout header = new LinearLayout(activity); header.setGravity(Gravity.CENTER_VERTICAL);
            TextView title = historyText("Chat History", 16); title.setTypeface(null, android.graphics.Typeface.BOLD);
            header.addView(title, new LinearLayout.LayoutParams(0, dp(activity,36), 1));
            TextView newChat = historyText("+ नई चैट", 13);
            newChat.setGravity(Gravity.CENTER); newChat.setSingleLine(true);
            header.addView(newChat, new LinearLayout.LayoutParams(dp(activity, 76), dp(activity,36)));
            TextView appearance = historyText("⚙", 21);
            appearance.setGravity(Gravity.CENTER); appearance.setContentDescription("Appearance Settings");
            header.addView(appearance, new LinearLayout.LayoutParams(dp(activity,30), dp(activity,36)));
            TextView close = historyText("×", 24); close.setGravity(Gravity.CENTER);
            header.addView(close, new LinearLayout.LayoutParams(dp(activity,30), dp(activity,36)));
            content.addView(header);
            OverlayStudyScope selector = new OverlayStudyScope(activity); content.addView(selector);
            EditText search = new EditText(activity); search.setSingleLine(true); search.setTextSize(13);
            search.setHint("बातचीत खोजें..."); search.setPadding(dp(activity,9),0,dp(activity,9),0);
            search.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_study_history_search, 0, 0, 0);
            search.setCompoundDrawablePadding(dp(activity,6));
            search.setBackground(CompactChatPopup.shape(activity, 0xffedf3fa, android.graphics.Color.TRANSPARENT, 9));
            content.addView(search, new LinearLayout.LayoutParams(-1, dp(activity,35)));
            android.widget.ScrollView scroll = new android.widget.ScrollView(activity);
            LinearLayout entries = new LinearLayout(activity); entries.setOrientation(LinearLayout.VERTICAL); scroll.addView(entries);
            content.addView(scroll, new LinearLayout.LayoutParams(-1,0,1));
            LinearLayout tools = new LinearLayout(activity);
            tools.setGravity(Gravity.CENTER_VERTICAL);
            TextView size = historyText(maximized ? "Normal size" : "Expand", 12);
            TextView minimize = historyText("Minimize", 12);
            for (TextView tool : new TextView[]{size, minimize}) {
                tool.setGravity(Gravity.CENTER);
                tools.addView(tool, new LinearLayout.LayoutParams(0, dp(activity, 44), 1));
            }
            content.addView(tools);
            appearance.setOnClickListener(v -> StudyChatControls.showTextSize(appearance, this::refreshChatSize));
            size.setOnClickListener(v -> { popup.dismiss(); toggleMaximize(); });
            minimize.setOnClickListener(v -> { popup.dismiss(); collapseCard(); });
            final OverlayStudyScope.Selection[] filter = {pageScope()};
            final boolean[] opened = {false};
            final Runnable[] refresh = new Runnable[1];
            refresh[0] = () -> {
                entries.removeAllViews();
                OverlayStudyScope.Selection f = filter[0];
                java.util.List<JSONObject> list = historyStore().list(owner, f.subjectId, f.chapterId,
                        f.subjectId > 0 || !f.subject.equals("General Studies") ? f.subject : "",
                        f.chapter, search.getText().toString());
                for (String group : new String[]{"आज","कल","पुरानी चैट"}) {
                    boolean added = false;
                    for (JSONObject data : list) {
                        if (!group.equals(SharedAiHistory.dateGroup(data.optLong("updated")))) continue;
                        if (!added) { entries.addView(historyText(group, 11)); added = true; }
                        LinearLayout row = new LinearLayout(activity); row.setGravity(Gravity.CENTER_VERTICAL);
                        TextView item = historyText((data.optBoolean("pinned") ? "📌 " : "") + data.optString("title") + "\n" + data.optString("subject")
                                + (data.optString("chapter").isEmpty() ? "" : " · " + data.optString("chapter")), 13);
                        item.setMaxLines(3); item.setPadding(dp(activity,8),dp(activity,7),dp(activity,6),dp(activity,7));
                        android.graphics.drawable.GradientDrawable itemBackground = new android.graphics.drawable.GradientDrawable();
                        itemBackground.setColor(0xffe9f1ff); itemBackground.setCornerRadius(dp(activity, 12));
                        itemBackground.setStroke(dp(activity, 1), 0xffd5e0f4);
                        item.setBackground(itemBackground);
                        row.addView(item,new LinearLayout.LayoutParams(0,-2,1));
                        TextView more = historyText("⋮",20); row.addView(more,new LinearLayout.LayoutParams(dp(activity,38),dp(activity,44)));
                        entries.addView(row);
                        item.setOnClickListener(v -> {
                            opened[0] = true;
                            openHistory(data); popup.dismiss();
                        });
                        more.setOnClickListener(v -> {
                            CompactChatPopup.show(more, content, java.util.Arrays.asList(
                                    data.optBoolean("pinned") ? "Unpin" : "Pin conversation", "Rename", "Delete"),
                                    content.getWidth() - dp(activity, 20), option -> {
                                if (option == 0) {
                                    try { data.put("pinned", !data.optBoolean("pinned")); historyStore().save(data); } catch (JSONException ignored) {}
                                    refresh[0].run();
                                } else if (option == 1) {
                                    EditText input = new EditText(activity); input.setText(data.optString("title")); input.setSingleLine(true);
                                    new com.google.android.material.dialog.MaterialAlertDialogBuilder(activity).setTitle("Rename").setView(input)
                                          .setNegativeButton(android.R.string.cancel,null).setPositiveButton("Save",(d,w)->{
                                              String name=input.getText().toString().trim();
                                              if (!name.isEmpty()) try { data.put("title",name); historyStore().save(data); } catch(JSONException ignored){}
                                              refresh[0].run();
                                          }).show();
                                } else {
                                    new com.google.android.material.dialog.MaterialAlertDialogBuilder(activity).setTitle("Delete conversation?")
                                          .setNegativeButton(android.R.string.cancel,null).setPositiveButton("Delete",(d,w)->{
                                              historyStore().delete(owner,data.optString("id"));
                                              if (sharedSessionId.equals(data.optString("id"))) beginHistoryScope(pageScope());
                                              refresh[0].run();
                                          }).show();
                                }
                            });
                        });
                    }
                }
                if (list.isEmpty()) entries.addView(historyText("इस विषय या अध्याय की कोई बातचीत नहीं मिली।",12));
            };
            selector.open(filter[0], selection -> { if (selection.profileId == owner) { filter[0] = selection; refresh[0].run(); } });
            search.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
                @Override public void onTextChanged(CharSequence s,int start,int before,int count){refresh[0].run();}
                @Override public void afterTextChanged(Editable e){}
            });
            newChat.setOnClickListener(v -> { opened[0]=true; beginHistoryScope(filter[0]); popup.dismiss(); });
            close.setOnClickListener(v -> popup.dismiss());
            popup.setOnDismissListener(() -> {
                selector.close();
                if (!opened[0] && !filter[0].matches(pageScope())) beginHistoryScope(filter[0]);
            });
            refresh[0].run();
            popup.showAsDropDown(companion.findViewById(R.id.buttonSmartAiMenu), 0, 0);
        }

        private TextView historyText(String value, int size) {
            TextView text = new TextView(activity); text.setText(value); text.setTextColor(0xff203b69);
            text.setTextSize(size); text.setGravity(Gravity.CENTER_VERTICAL); return text;
        }

        private void beginHistoryScope(OverlayStudyScope.Selection scope) {
            if (profile == null || requestInProgress || scope.profileId != profile.getProfileId()) return;
            selectedHistoryScope = scope; subjectName = scope.subject; chapterTitle = scope.chapter;
            sharedSessionId = java.util.UUID.randomUUID().toString();
            turns.clear(); currentChapterReference = null; approvedLessonContent = null;
            chapterLoading = false; chapterUnavailable = false;
            ((TextView) companion.findViewById(R.id.textSmartAiContext)).setText(scope.label());
            renderAllTurns(); if (scope.chapterId > 0) loadApprovedChapterContent();
        }

        private void openHistory(JSONObject data) {
            if (profile == null || data.optLong("owner") != profile.getProfileId()) return;
            beginHistoryScope(new OverlayStudyScope.Selection(profile.getProfileId(), data.optLong("subjectId"),
                    data.optString("subject"), data.optLong("chapterId"), data.optString("chapter")));
            sharedSessionId = data.optString("id");
            restoreSharedTurns(data);
        }

        private void restoreSharedTurns(JSONObject data) {
            turns.clear();
            String content = data.optString("content");
            String[] items = content.split("\\n\\nआप: ");
            for (int i = 1; i < items.length; i++) {
                int split = items[i].indexOf("\n\nStudy Saathi\n");
                if (split < 0) continue;
                String q = items[i].substring(0, split);
                String a = items[i].substring(split + "\n\nStudy Saathi\n".length());
                int source = a.indexOf("\n\n[[CHAPTER_SOURCE]]");
                if (source >= 0) a = a.substring(0, source);
                turns.add(new SmartCompanionConversationStore.Turn(q,a,"History",false,data.optLong("updated")));
            }
            renderAllTurns();
        }

        private void saveSharedTurns() { saveSharedTurns(false); }

        private void saveSharedTurns(boolean appendLatest) {
            if (profile == null || turns.isEmpty()) return;
            OverlayStudyScope.Selection scope = pageScope();
            try {
                JSONObject old = historyStore().get(sharedSessionId);
                StringBuilder content = new StringBuilder(old != null && appendLatest ? old.optString("content") : "Study Saathi AI");
                String memory = old != null && appendLatest ? old.optString("memory") : "";
                List<SmartCompanionConversationStore.Turn> saving = old != null && appendLatest
                        ? java.util.Collections.singletonList(turns.get(turns.size()-1)) : turns;
                for (SmartCompanionConversationStore.Turn turn : saving) {
                    content.append("\n\nआप: ").append(turn.getQuestion()).append("\n\nStudy Saathi\n").append(turn.getAnswer());
                    memory = com.tridev.studysaathi.data.ai.ConversationContextBudget.append(memory, turn.getQuestion(), turn.getAnswer());
                }
                if (old != null && old.optLong("owner") != profile.getProfileId()) return;
                JSONObject data = new JSONObject().put("id", sharedSessionId).put("owner", profile.getProfileId())
                        .put("title", old != null ? old.optString("title") : turns.get(0).getQuestion())
                        .put("subjectId",scope.subjectId).put("chapterId",scope.chapterId).put("subject",scope.subject).put("chapter",scope.chapter)
                        .put("content",content.toString()).put("memory",memory).put("updated",System.currentTimeMillis())
                        .put("pinned",old != null && old.optBoolean("pinned"));
                historyStore().save(data);
            } catch (JSONException ignored) {}
        }

        private void loadProfile() {
            if (profileLoading || requestInProgress || profileContextInvalid) return;
            profileLoading = true;
            new StudentProfileRepository(activity).getActiveProfile(
                    new StudentProfileRepository.SingleProfileCallback() {
                        @Override
                        public void onSuccess(
                                @Nullable StudentProfileEntity loadedProfile
                        ) {
                            if (closed) {
                                return;
                            }
                            profileLoading = false;
                            if (profile != null && (loadedProfile == null
                                    || profile.getProfileId() != loadedProfile.getProfileId())) {
                                invalidateProfileContext();
                                return;
                            }
                            profile = loadedProfile;
                            hideStatus();
                            if (loadedProfile == null) {
                                return;
                            }
                            JSONObject active = historyStore().get(sharedSessionId);
                            OverlayStudyScope.Selection scope = pageScope();
                            if (active == null) {
                                java.util.List<JSONObject> list = historyStore().list(loadedProfile.getProfileId(),
                                        scope.subjectId, scope.chapterId, scope.subject, scope.chapter, "");
                                for (JSONObject candidate : list) {
                                    if (candidate.optLong("chapterId") == scope.chapterId
                                            && candidate.optString("chapter").equals(scope.chapter)) {
                                        active = candidate; sharedSessionId = active.optString("id"); break;
                                    }
                                }
                            }
                            if (active != null && active.optLong("owner") == loadedProfile.getProfileId()) {
                                restoreSharedTurns(active);
                            } else if (selectedHistoryScope == null) {
                                turns.clear();
                                turns.addAll(conversationStore.load(memoryScope(loadedProfile.getProfileId())));
                                saveSharedTurns();
                                renderAllTurns();
                            }
                            if (currentChapterReference == null && !chapterLoading) loadApprovedChapterContent();
                            if (!turns.isEmpty()) {
                                showTemporaryStatus(
                                        R.string.smart_companion_restored
                                );
                            }
                        }

                        @Override
                        public void onError(@NonNull Exception exception) {
                            profileLoading = false;
                            if (!closed) {
                                hideStatus();
                            }
                        }
                    }
            );
        }

        private void refreshFromStore() {
            if (!closed) loadProfile();
        }

        private void invalidateProfileContext() {
            profileContextInvalid = true;
            profile = null;
            turns.clear();
            approvedLessonContent = null;
            currentChapterReference = null;
            renderAllTurns();
            showComposerError("विद्यार्थी प्रोफ़ाइल बदल गई। नया अध्ययन पेज खोलें।");
        }

        private boolean chapterLoading;
        private boolean chapterUnavailable;

        private long exactChapterId() {
            if (selectedHistoryScope != null) return selectedHistoryScope.chapterId;
            return firstPositiveLongExtra(activity,
                    ExactSchoolBookLessonContract.EXTRA_EXACT_CHAPTER_ROW_ID,
                    "extra_reader_chapter_row_id", "extra_chapter_row_id", "chapter_row_id");
        }

        private void loadApprovedChapterContent() {
            final long chapterId = exactChapterId();
            final StudentProfileEntity owner = profile;
            if (chapterId <= 0 || owner == null || profileContextInvalid) return;
            chapterLoading = true;
            chapterUnavailable = false;
            new com.tridev.studysaathi.data.repository.SchoolBookChapterRepository(activity)
                    .getChapterByRowId(chapterId,
                        new com.tridev.studysaathi.data.repository.SchoolBookChapterRepository.SingleChapterCallback() {
                            @Override public void onSuccess(@Nullable com.tridev.studysaathi.data.local.entity.SchoolBookChapterEntity chapter) {
                                if (!currentOwner()) return;
                                if (chapter == null) { unavailable(); return; }
                                new com.tridev.studysaathi.data.repository.SchoolBookRepository(activity)
                                    .getBookByRowId(chapter.getBookRowId(),
                                        new com.tridev.studysaathi.data.repository.SchoolBookRepository.SingleBookCallback() {
                                            @Override public void onSuccess(@Nullable com.tridev.studysaathi.data.local.entity.SchoolBookEntity book) {
                                                if (!currentOwner()) return;
                                                if (book == null) { unavailable(); return; }
                                                verifySubject(book.getSubjectRowId());
                                            }
                                            @Override public void onError(@NonNull Exception e) { unavailable(); }
                                        });
                            }
                            @Override public void onError(@NonNull Exception e) { unavailable(); }

                            private boolean currentOwner() {
                                return !closed && !profileContextInvalid && profile != null
                                        && profile.getProfileId() == owner.getProfileId() && exactChapterId() == chapterId;
                            }

                            private void unavailable() {
                                if (!currentOwner()) return;
                                chapterLoading = false;
                                chapterUnavailable = true;
                            }

                            private void verifySubject(long subjectId) {
                                new com.tridev.studysaathi.data.repository.SchoolSubjectRepository(activity)
                                    .getSubjectByRowId(subjectId,
                                        new com.tridev.studysaathi.data.repository.SchoolSubjectRepository.SingleSubjectCallback() {
                                            @Override public void onSuccess(@Nullable com.tridev.studysaathi.data.local.entity.SchoolSubjectEntity subject) {
                                                if (!currentOwner()) return;
                                                if (subject == null || subject.getProfileId() != owner.getProfileId()
                                                        || !subject.isAiTutorEnabled()) {
                                                    unavailable();
                                                    return;
                                                }
                                                loadVerifiedContent();
                                            }
                                            @Override public void onError(@NonNull Exception e) { unavailable(); }
                                        });
                            }

                            private void loadVerifiedContent() {
                                new SchoolBookChapterContentRepository(activity)
                                        .getApprovedContentForChapter(chapterId,
                                            new SchoolBookChapterContentRepository.SingleContentCallback() {
                                                @Override public void onSuccess(@Nullable SchoolBookChapterContentEntity content) {
                                                    if (currentOwner() && content != null) {
                                                        approvedLessonContent = SchoolBookChapterContentLessonMapper
                                                                .toLessonContent(chapterTitle, content);
                                                    }
                                                }
                                                @Override public void onError(@NonNull Exception e) { }
                                            });
                                DigitalChapterReference.load(activity, chapterId, new DigitalChapterReference.Callback() {
                                    @Override public void onLoaded(DigitalChapterReference reference) {
                                        if (!currentOwner()) return;
                                        currentChapterReference = reference;
                                        chapterLoading = false;
                                        chapterUnavailable = !reference.hasText();
                                    }
                                    @Override public void onError(Exception e) { unavailable(); }
                                });
                            }
                        });
        }

        private DigitalChapterReference currentChapterReference;

        @NonNull
        private String buildApprovedReferenceForQuestion(@NonNull String question) {
            String previous = turns.isEmpty() ? "" : turns.get(turns.size() - 1).getQuestion();
            return currentChapterReference == null ? "" : currentChapterReference.forQuestion(question, previous);
        }

        private void toggleCard() {
            boolean opening = card.getVisibility() != View.VISIBLE;
            if (!opening) {
                collapseCard();
                return;
            }
            dismissArea.setVisibility(View.VISIBLE);
            card.setAlpha(0f);
            card.setScaleX(0.94f);
            card.setScaleY(0.94f);
            card.setVisibility(View.VISIBLE);
            aiButton.setVisibility(View.GONE);
            fitCardToViewport();
            card.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(180L)
                    .start();
            refreshChatSize();
        }

        private void collapseCard() {
            voiceNote.clear();
            finishDictation(true);
            attachments.close();
            hideComposerKeyboard();
            card.animate().cancel();
            card.setVisibility(View.GONE);
            aiButton.setVisibility(View.VISIBLE);
            dismissArea.setVisibility(View.GONE);
        }

        private void submitFollowUp(@NonNull String prompt) {
            if (turns.isEmpty()) {
                Snackbar.make(
                        companion,
                        R.string.smart_companion_no_previous_answer,
                        Snackbar.LENGTH_SHORT
                ).show();
                return;
            }
            submitQuestion(prompt, null);
        }

        private void submitComposerQuestion() {
            if (requestInProgress || profileLoading || profile == null) return;
            String question = safe(questionInput.getText());
            com.tridev.studysaathi.overlay.OverlayDocumentText document = pendingDocument;
            pendingDocument = null;
            Bitmap image = takePendingQuestionImage();
            if (document != null) {
                if (question.isEmpty()) question = "इस डॉक्यूमेंट को आसान भाषा में समझाओ।";
                question += "\n\nसंदर्भ दस्तावेज़ (" + document.name + "):\n" + document.text;
            } else if (image != null && question.isEmpty()) {
                question = "इस फोटो में दिए गए सवाल को आसान तरीके से समझाओ।";
            }
            submitQuestion(question, image);
            refreshComposer();
        }

        private void showComposerError(String message) {
            statusText.setText(message);
            statusText.setVisibility(View.VISIBLE);
        }

        private void submitVoiceNote(byte[] audio) {
            submitQuestion("वॉइस नोट", null, audio);
        }

        private void submitQuestion(@NonNull String question, @Nullable Bitmap questionImage) {
            submitQuestion(question, questionImage, null);
        }

        private void submitQuestion(@NonNull String question, @Nullable Bitmap questionImage,
                                    @Nullable byte[] audio) {
            if (requestInProgress || profileLoading || profileContextInvalid) {
                recycle(questionImage);
                return;
            }
            if (question.isEmpty()) {
                recycle(questionImage);
                Snackbar.make(
                        companion,
                        R.string.smart_companion_empty_question,
                        Snackbar.LENGTH_SHORT
                ).show();
                return;
            }
            StudentProfileEntity activeProfile = profile;
            if (activeProfile == null) {
                recycle(questionImage);
                showTemporaryStatus(
                        R.string.smart_companion_profile_loading
                );
                return;
            }

            if (chapterLoading || chapterUnavailable) {
                recycle(questionImage);
                showComposerError(chapterLoading ? "स्वीकृत डिजिटल पाठ लोड हो रहा है।"
                        : "इस चैप्टर का स्वीकृत डिजिटल पाठ उपलब्ध नहीं है।");
                return;
            }
            requestInProgress = true;
            refreshComposer();
            new StudentProfileRepository(activity).getActiveProfile(
                    new StudentProfileRepository.SingleProfileCallback() {
                        @Override public void onSuccess(@Nullable StudentProfileEntity current) {
                            if (closed) { recycle(questionImage); return; }
                            if (current == null || current.getProfileId() != activeProfile.getProfileId()) {
                                recycle(questionImage);
                                requestInProgress = false;
                                invalidateProfileContext();
                                refreshComposer();
                                return;
                            }
                            sendScopedQuestion(question, questionImage, audio, current);
                        }
                        @Override public void onError(@NonNull Exception error) {
                            recycle(questionImage);
                            if (closed) return;
                            requestInProgress = false;
                            refreshComposer();
                            showComposerError("विद्यार्थी प्रोफ़ाइल जाँची नहीं जा सकी।");
                        }
                    });
        }

        private void sendScopedQuestion(String question, @Nullable Bitmap questionImage,
                                        @Nullable byte[] audio, StudentProfileEntity activeProfile) {
            if (audio == null) questionInput.setText("");
            refreshComposer();
            showStatus(R.string.smart_companion_thinking);

            String effectiveSubject = subjectName.isEmpty()
                    ? "General Studies"
                    : subjectName;
            AdaptiveLearningLevelResolver.AdaptiveLevel adaptiveLevel =
                    new AdaptiveLearningLevelResolver(activity).resolve(
                            activeProfile.getProfileId(), effectiveSubject, chapterTitle, question);
            StudentMisconceptionDetector.Detection misconception =
                    StudentMisconceptionDetector.inspect(effectiveSubject, question);
            LearningStylePreference.Style learningStyle =
                    new LearningStyleMemoryStore(activity).recordAndResolve(
                            activeProfile.getProfileId(), question);
            FirebaseStudyTutorClient.TutorRequest request =
                    new FirebaseStudyTutorClient.TutorRequest(
                            activeProfile.getStudentName(),
                            activeProfile.getEducationBoard(),
                            activeProfile.getStudentClass(),
                            activeProfile.getExplanationLanguage(),
                            effectiveSubject,
                            chapterTitle,
                            audio == null ? question : "Listen to the student's voice note and answer the question. If unclear, ask them to repeat.",
                            SmartCompanionConversationStore.buildConversationContext(turns, question),
                            buildApprovedReferenceForQuestion(question),
                            adaptiveLevel.getRequestValue(),
                            misconception.getRequestContext(),
                            learningStyle.getRequestValue(), true
                    );

            FirebaseStudyTutorClient.TutorResultCallback callback =
                    new FirebaseStudyTutorClient.TutorResultCallback() {
                        @Override
                        public void onSuccess(
                                @NonNull SmartTutorAnswerResult result
                        ) {
                            recycle(questionImage);
                            if (closed) {
                                return;
                            }
                            requestInProgress = false;
                            refreshComposer();
                            hideStatus();
                            addSuccessfulTurn(
                                    question,
                                    result,
                                    effectiveSubject,
                                    adaptiveLevel,
                                    misconception
                            );
                        }

                        @Override
                        public void onError(@NonNull Throwable throwable) {
                            recycle(questionImage);
                            if (closed) {
                                return;
                            }
                            requestInProgress = false;
                            refreshComposer();

                            LessonContent localLesson =
                                    approvedLessonContent;
                            if (questionImage == null && audio == null
                                    && localLesson != null) {
                                String localAnswer =
                                        DoubtAssistantEngine.createAnswer(
                                                question,
                                                effectiveSubject,
                                                chapterTitle,
                                                localLesson,
                                                activeProfile
                                                        .getExplanationLanguage()
                                        );
                                SmartTutorAnswerResult localResult =
                                        SmartTutorAnswerResult
                                                .fromVerifiedOfflineKnowledge(
                                                        localAnswer,
                                                        "Parent-approved chapter",
                                                        "chapter-local"
                                                );
                                hideStatus();
                                addSuccessfulTurn(
                                        question,
                                        localResult,
                                        effectiveSubject,
                                        adaptiveLevel,
                                        misconception
                                );
                                return;
                            }

                            showTemporaryStatus(
                                    R.string.smart_companion_answer_failed
                            );
                        }
                    };
            if (audio == null) {
                tutorClient.askQuestionWithResult(request, questionImage, callback);
            } else {
                tutorClient.askAudioQuestionWithResult(request, audio, callback);
            }
        }

        private void addSuccessfulTurn(
                @NonNull String question,
                @NonNull SmartTutorAnswerResult result,
                @NonNull String effectiveSubject,
                @NonNull AdaptiveLearningLevelResolver.AdaptiveLevel adaptiveLevel,
                @NonNull StudentMisconceptionDetector.Detection misconception
        ) {
            String answer = formatForStudentClass(
                    result.getRawAnswerText()
            );
            String source = result.getAnswerSource().getDisplayLabel()
                    + " • "
                    + result.getConfidenceLevel().getDisplayLabel()
                    + " • "
                    + adaptiveLevel.getDisplayLabel();
            if (misconception.shouldReview()) {
                source += " • " + misconception.getDisplayLabel();
            }
            SmartCompanionConversationStore.Turn turn =
                    new SmartCompanionConversationStore.Turn(
                            question,
                            answer,
                            source,
                            result.isVerified(),
                            System.currentTimeMillis()
                    );
            if (result.getAnswerSource() != SmartTutorAnswerResult.AnswerSource.LOCAL_FALLBACK) {
                turns.add(turn);
                // Match the persisted rolling history; the current UI may still display older turns.

                saveSharedTurns(true);
            }
            new StudentKnowledgeGraphStore(activity).recordAnswer(
                    profile.getProfileId(),
                    effectiveSubject,
                    chapterTitle,
                    question,
                    result
            );
            new StudentKnowledgeGraphStore(activity).recordMisconceptionReview(
                    profile.getProfileId(), effectiveSubject, chapterTitle,
                    question, misconception);
            renderTurn(turn);
            scrollToBottom();
            saveParentInsight(
                    question,
                    answer,
                    effectiveSubject
            );
        }

        private void renderAllTurns() {
            while (conversationContainer.getChildCount() > 1) {
                conversationContainer.removeViewAt(1);
            }
            welcomeText.setVisibility(
                    turns.isEmpty() ? View.VISIBLE : View.GONE
            );
            for (SmartCompanionConversationStore.Turn turn : turns) {
                renderTurn(turn);
            }
            scrollToBottom();
        }

        private void renderTurn(
                @NonNull SmartCompanionConversationStore.Turn turn
        ) {
            welcomeText.setVisibility(View.GONE);
            addBubble(turn.getQuestion(), true);
            addBubble(turn.getAnswer(), false);
        }

        private void addBubble(String message, boolean outgoing) {
            TextView bubble = outgoing ? new TextView(activity)
                    : new com.tridev.studysaathi.ui.widget.StudyMarkdownTextView(activity);
            bubble.setText(message);
            bubble.setTextSize(StudyChatControls.textSize(activity));
            bubble.setTextColor(0xff1b2b42);
            bubble.setTextIsSelectable(true);
            bubble.setPadding(dp(activity, outgoing ? 11 : 18), dp(activity, 9),
                    dp(activity, outgoing ? 18 : 11), dp(activity, 9));
            bubble.setBackground(new OverlayBubbleDrawable(outgoing,
                    outgoing ? 0xffe6efff : 0xffedf8f3,
                    outgoing ? 0xffbdd2f7 : 0xffc7e5d5,
                    activity.getResources().getDisplayMetrics().density));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.setMargins(dp(activity, outgoing ? 32 : 2), dp(activity, 7),
                    dp(activity, outgoing ? 2 : 32), 0);
            conversationContainer.addView(bubble, params);
        }

        private void refreshChatSize() {
            int size = StudyChatControls.textSize(activity);
            questionInput.setTextSize(size);
            welcomeText.setTextSize(size);
            renderAllTurns();
        }

        private void hideComposerKeyboard() {
            android.view.inputmethod.InputMethodManager keyboard =
                    activity.getSystemService(android.view.inputmethod.InputMethodManager.class);
            if (keyboard != null) keyboard.hideSoftInputFromWindow(questionInput.getWindowToken(), 0);
            questionInput.clearFocus();
        }

        private void refreshComposer() {
            photoPreview.show(pendingQuestionImage, requestInProgress || dictation != null);
            documentPreview.show(pendingDocument == null ? null : pendingDocument.name, pendingDocument == null ? null : pendingDocument.text, requestInProgress || dictation != null);
            composer.render(dictation != null, questionInput.length() > 0 || pendingQuestionImage != null
                    || pendingDocument != null, requestInProgress);
        }


        private void saveParentInsight(
                @NonNull String question,
                @NonNull String answer,
                @NonNull String effectiveSubject
        ) {
            StudentProfileEntity activeProfile = profile;
            if (activeProfile == null) {
                return;
            }
            DoubtHistoryEntity history = new DoubtHistoryEntity();
            history.setProfileId(activeProfile.getProfileId());
            history.setEducationBoard(activeProfile.getEducationBoard());
            history.setStudentClass(activeProfile.getStudentClass());
            history.setSubjectName(effectiveSubject);
            history.setChapterTitle(chapterTitle);
            history.setQuestionText(question);
            history.setAnswerText(answer);
            history.setExplanationLanguage(
                    activeProfile.getExplanationLanguage()
            );
            history.setCreatedAt(System.currentTimeMillis());
            doubtHistoryRepository.saveHistory(
                    history,
                    new DoubtHistoryRepository.SaveHistoryCallback() {
                        @Override
                        public void onSuccess(long historyId) {
                            // Parent insight saved.
                        }

                        @Override
                        public void onError(@NonNull Exception exception) {
                            // The answer remains usable even if analytics fail.
                        }
                    }
            );
        }

        private void clearConversation() {
            StudentProfileEntity activeProfile = profile;
            if (activeProfile == null || requestInProgress || profileLoading) {
                return;
            }
            beginHistoryScope(pageScope());
        }

        private void launchVoice() {
            if (requestInProgress || dictation != null) return;
            if (androidx.core.content.ContextCompat.checkSelfPermission(activity,
                    android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                SmartAiCompanionInputFragment fragment = SmartAiCompanionInputFragment.find(activity);
                if (fragment != null) fragment.requestInlineMicrophone();
                return;
            }
            hideComposerKeyboard();
            voiceDraft = safe(questionInput.getText());
            dictation = new InlineDictation(activity, new InlineDictation.Listener() {
                @Override public void level(float rms) {
                    composer.wave.setVisibility(View.VISIBLE);
                    composer.wave.setLevel(rms);
                    composer.voiceStatus.setText(R.string.overlay_listening);
                }
                @Override public void silence() {
                    composer.wave.setVisibility(View.INVISIBLE);
                    composer.voiceStatus.setText(R.string.overlay_finish_text);
                }
                @Override public void partial(String text) {
                    questionInput.setText(voiceDraft.isEmpty() ? text : voiceDraft + " " + text);
                    questionInput.setSelection(questionInput.length());
                }
                @Override public void complete(String text, boolean failed) {
                    if (!text.isEmpty()) partial(text);
                    finishDictation(false);
                    if (failed) statusText.setText("आवाज़ नहीं मिली। फिर से कोशिश करें।");
                    if (failed) statusText.setVisibility(View.VISIBLE);
                }
            });
            try {
                composer.voiceStatus.setText(R.string.overlay_begin_speaking);
                dictation.start(profile == null ? "" : profile.getExplanationLanguage());
                refreshComposer();
            } catch (RuntimeException failure) {
                finishDictation(false);
                statusText.setText("बोलकर टाइप करना उपलब्ध नहीं है।");
                statusText.setVisibility(View.VISIBLE);
            }
        }

        private void finishDictation(boolean restore) {
            if (dictation == null) return;
            dictation.cancel();
            dictation = null;
            if (restore) questionInput.setText(voiceDraft);
            voiceDraft = "";
            refreshComposer();
        }

        private void chooseDocument() {
            SmartAiCompanionInputFragment fragment = SmartAiCompanionInputFragment.find(activity);
            if (fragment != null) fragment.launchDocument();
        }

        private void clearComposerAttachment() {
            recycle(pendingQuestionImage);
            pendingQuestionImage = null;
            pendingDocument = null;
            hideStatus();
            refreshComposer();
        }

        private void launchQuestionPhoto(boolean camera) {
            SmartAiCompanionInputFragment fragment = SmartAiCompanionInputFragment.find(activity);
            if (fragment == null || requestInProgress || dictation != null) return;
            hideComposerKeyboard();
            try {
                android.util.Log.i("StudyPhotoFlow", "In-app AI picker: " + (camera ? "camera" : "gallery"));
                if (camera) fragment.launchCamera();
                else fragment.launchGallery();
            } catch (RuntimeException error) {
                android.util.Log.w("StudyPhotoFlow", "In-app AI input could not start", error);
                showComposerError("फोटो चुनने का विकल्प अभी उपलब्ध नहीं है।");
            }
        }

        private void submitPhoto(@NonNull Uri imageUri) {
            showStatus(R.string.smart_companion_thinking);
            imageLoader.loadForAi(
                    imageUri,
                    new QuestionImageBitmapLoader.ImageLoadCallback() {
                        @Override
                        public void onSuccess(@NonNull Bitmap bitmap) {
                            if (closed) {
                                recycle(bitmap);
                                return;
                            }
                            attachCameraBitmap(bitmap);
                        }

                        @Override
                        public void onError(@NonNull Throwable throwable) {
                            if (!closed) {
                                showTemporaryStatus(
                                        R.string
                                                .smart_companion_answer_failed
                                );
                            }
                        }
                    }
            );
        }

        private void attachCameraBitmap(@NonNull Bitmap bitmap) {
            if (closed) {
                recycle(bitmap);
                return;
            }
            recycle(pendingQuestionImage);
            pendingQuestionImage = bitmap;
            questionInput.requestFocus();
            questionInput.setHint("जैसे: सवाल नं. 3 का जवाब बताओ");
            pendingDocument = null;
            refreshComposer();
            showTemporaryStatus(R.string.smart_companion_photo_ready);
        }

        @Nullable
        private Bitmap takePendingQuestionImage() {
            Bitmap image = pendingQuestionImage;
            pendingQuestionImage = null;
            return image;
        }

        private void startPulse() {
            pulseAnimator = ObjectAnimator.ofFloat(
                    aiButton,
                    View.SCALE_X,
                    1f,
                    1.06f,
                    1f
            );
            pulseAnimator.setDuration(2200L);
            pulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
            pulseAnimator.start();
        }

        private void showStatus(int stringResource) {
            statusText.setText(stringResource);
            statusText.setVisibility(View.VISIBLE);
        }

        private void hideStatus() {
            statusText.setVisibility(View.GONE);
        }

        private void showTemporaryStatus(int stringResource) {
            showStatus(stringResource);
            statusText.removeCallbacks(this::hideStatus);
            statusText.postDelayed(this::hideStatus, 3200L);
        }

        private void scrollToBottom() {
            conversationScroll.post(() ->
                    conversationScroll.fullScroll(View.FOCUS_DOWN)
            );
        }

        private void close() {
            closed = true;
            voiceNote.clear();
            finishDictation(true);
            documentReader.shutdownNow();
            imageLoader.close();
            recycle(pendingQuestionImage);
            pendingQuestionImage = null;
            if (pulseAnimator != null) {
                pulseAnimator.cancel();
            }
        }
    }

    @NonNull
    private static String formatForStudentClass(
            @NonNull String rawAnswer
    ) {
        String answer = safe(rawAnswer);
        if (answer.isEmpty()) {
            return answer;
        }
        String lower = answer.toLowerCase();
        StringBuilder formatted = new StringBuilder();
        if (!lower.contains("सरल उत्तर")
                && !lower.contains("simple answer")) {
            formatted.append("सरल उत्तर\n");
        }
        formatted.append(answer);
        if (!lower.contains("उदाहरण")
                && !lower.contains("example")) {
            formatted.append(
                    "\n\nआसान उदाहरण\n"
                            + "इसी नियम या विचार को अपनी किताब के ऐसे ही एक सवाल पर लगाकर देखो।"
            );
        }
        if (!lower.contains("अभ्यास")
                && !lower.contains("practice")) {
            formatted.append(
                    "\n\nछोटा अभ्यास प्रश्न\n"
                            + "क्या तुम इस उत्तर को अपने शब्दों में एक वाक्य में बता सकती हो?"
            );
        }
        return formatted.toString();
    }

    @NonNull
    private static String resolvePageContext(@NonNull Activity activity) {
        CharSequence title = activity.getTitle();
        if (!TextUtils.isEmpty(title)
                && !activity.getString(R.string.app_name)
                .contentEquals(title)) {
            return title.toString().trim();
        }
        return activity.getClass().getSimpleName()
                .replace("Activity", "")
                .replaceAll("([a-z])([A-Z])", "$1 $2")
                .trim();
    }

    @NonNull
    private static String firstNonEmptyExtra(
            @NonNull Activity activity,
            @NonNull String... keys
    ) {
        for (String key : keys) {
            String value = safe(
                    activity.getIntent().getStringExtra(key)
            );
            if (!value.isEmpty()) {
                return value;
            }
        }
        return "";
    }

    private static long firstPositiveLongExtra(
            @NonNull Activity activity,
            @NonNull String... keys
    ) {
        for (String key : keys) {
            long value = activity.getIntent().getLongExtra(key, 0L);
            if (value > 0L) {
                return value;
            }
        }
        return 0L;
    }

    @NonNull
    private static String safe(@Nullable Object value) {
        return value == null ? "" : value.toString().trim();
    }

    private static int dp(@NonNull Activity activity, int value) {
        return Math.round(
                value * activity.getResources()
                        .getDisplayMetrics().density
        );
    }

    private static void recycle(@Nullable Bitmap bitmap) {
        if (bitmap != null && !bitmap.isRecycled()) {
            bitmap.recycle();
        }
    }

    private static boolean isStudentLearningScreen(
            @NonNull Activity activity
    ) {
        return !(activity instanceof MainActivity)
                && !(activity instanceof UserModeSelectionActivity)
                && !(activity instanceof StudentProfileActivity)
                && !(activity instanceof StudentProfilesActivity)
                && !(activity instanceof AskStudySaathiActivity)
                && !(activity instanceof com.tridev.studysaathi.WhiteboardActivity)
                && !(activity instanceof DoubtHistoryActivity)
                && !(activity instanceof ParentDashboardActivity)
                && !(activity instanceof SchoolCurriculumSetupActivity)
                && !(activity instanceof BookCoverScanActivity)
                && !(activity instanceof BookContentsScanActivity)
                && !(activity instanceof com.tridev.studysaathi.photo.StudyPhotoEditorActivity)
                && !(activity instanceof BookContentsReviewActivity)
                && !(activity instanceof BookLearningImportActivity)
                && !(activity instanceof BookChapterBoundaryReviewActivity)
                && !(activity instanceof BookMatchReviewActivity)
                && !(activity instanceof ManualSchoolBookActivity)
                && !(activity instanceof ManualSchoolBookChapterActivity)
                && !(activity instanceof SchoolBookChapterContentEditorActivity)
                && !(activity instanceof SchoolBookChapterPageReviewActivity)
                && !(activity instanceof BackupRestoreActivity)
                && !(activity instanceof BackupExportActivity)
                && !(activity instanceof CloudAccountActivity)
                && !(activity instanceof CloudBackupDiagnosticActivity);
    }

    private static boolean hasAuthenticatedUser() {
        try {
            return FirebaseAuth.getInstance().getCurrentUser() != null;
        } catch (RuntimeException exception) {
            /*
             * Authentication initialization failure must never expose the
             * learning assistant on a public/pre-login screen.
             */
            return false;
        }
    }
}
