package com.tridev.studysaathi.overlay;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ResultReceiver;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import androidx.core.os.BundleCompat;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.SystemClock;
import java.io.File;
import java.io.IOException;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import com.tridev.studysaathi.ui.StudyChatControls;
import com.tridev.studysaathi.ui.CompactChatPopup;
import android.widget.PopupWindow;

import androidx.appcompat.widget.AppCompatEditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.tridev.studysaathi.R;
import com.tridev.studysaathi.data.learning.DigitalChapterReference;
import com.tridev.studysaathi.data.ai.BookAnswerGroundingValidator;
import com.tridev.studysaathi.data.ai.CloudflareStudyTutor;
import com.tridev.studysaathi.data.ai.FirebaseStudyTutorClient;
import com.tridev.studysaathi.data.ai.QuestionImageBitmapLoader;
import com.tridev.studysaathi.data.ai.SmartTutorAnswerResult;
import com.tridev.studysaathi.data.local.entity.StudentProfileEntity;
import com.tridev.studysaathi.data.learning.StudentKnowledgeGraphStore;
import com.tridev.studysaathi.data.learning.AdaptiveLearningLevelResolver;
import com.tridev.studysaathi.data.learning.LearningStyleMemoryStore;
import com.tridev.studysaathi.data.learning.LearningStylePreference;
import com.tridev.studysaathi.data.learning.StudentMisconceptionDetector;
import com.tridev.studysaathi.data.repository.StudentProfileRepository;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Floating Study AI that stays above the current app without opening Dashboard. */
public final class StudyOverlayBubbleService extends Service {
    private static final String CHANNEL = "study_ai_overlay";
    static final String ACTION_TOGGLE = "com.tridev.studysaathi.overlay.TOGGLE";
    static final String EXTRA_ATTACHMENT_RESULT = "overlay_attachment_result";
    private static final String PREFS = "study_ai_overlay_preferences";
    private static final String KEY_ALPHA = "bubble_alpha";
    private static final String KEY_PANEL_WIDTH = "panel_width";
    private static final String KEY_PANEL_HEIGHT = "panel_height";
    private static final String KEY_PANEL_X = "panel_x";
    private static final String KEY_PANEL_Y = "panel_y";
    private static final String KEY_CHATS = "overlay_chats";
    private static final String KEY_ACTIVE_CHAT = "active_overlay_chat";
    private static final String PAGE_SOURCE_MARKER = "\n\n[[CHAPTER_SOURCE]]";
    private static final java.util.regex.Pattern PAGE_BLOCK = java.util.regex.Pattern.compile(
            "\\[\\[VERIFIED_BOOK_PAGE page=([0-9]+)(?: [^\\n]*)?\\]\\]\\n(.*?)\\n\\[\\[END_VERIFIED_BOOK_PAGE\\]\\]",
            java.util.regex.Pattern.DOTALL);

    private WindowManager windowManager;
    private TextView bubble;
    private WindowManager.LayoutParams bubbleParams;
    private FrameLayout panel;
    private View dismissLayer;
    private android.app.Notification overlayNotification;
    private InlineDictation inlineDictation;
    private boolean microphoneForeground;
    private StudyChatControls.Attachments attachments;
    private View historyScrim;
    private LinearLayout historyDrawer;
    private LinearLayout historyList;
    private EditText historySearch;
    private OverlayStudyScope.Selection historyFilter = OverlayStudyScope.Selection.GENERAL;
    private long historyProfileId;
    private long verifiedPanelOwner;
    private com.tridev.studysaathi.data.ai.SharedAiHistory sharedHistory;

    private WindowManager.LayoutParams panelParams;
    private LinearLayout transcript;
    private TextView status;
    private UniversalStudyScopeBar scopeSheet;
    private PopupWindow historyPopup;
    private boolean attachmentLoading;
    private EditText question;
    private ScrollView conversation;
    private OverlayComposerView composer;
    private ResultReceiver voiceControls;
    private boolean dictating;
    private boolean voiceStopping;
    private int voiceGeneration;
    private String originalDraft = "";
    private int preferredPanelHeight;
    private int preferredPanelY;
    private boolean imeAdjusted;
    private ObjectAnimator pulse;
    private FirebaseStudyTutorClient tutorClient;
    private QuestionImageBitmapLoader questionImageBitmapLoader;
    private StudyChatControls.PhotoPreview photoPreview;
    private com.tridev.studysaathi.ui.widget.StructuredOcrAttachmentPreview documentPreview;
    private boolean attachmentPickerOpen;
    @Nullable private Bitmap pendingQuestionImage;
    @Nullable private OverlayDocumentText pendingDocument;
    private final java.util.concurrent.ExecutorService documentExecutor =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private int attachmentToken;
    private boolean asking;
    private int resizeCorner;
    private int resizeStartWidth;
    private int resizeStartHeight;
    private float resizeDownX;
    private float resizeDownY;
    private final List<OverlayChat> chats = new ArrayList<>();
    private OverlayVoiceNoteView noteRow;
    private String draftNoteId;
    private ResultReceiver noteControls;
    private boolean noteRecording;
    private boolean noteReady;
    private boolean noteStopping;
    private long noteStartedAt;
    private long noteDuration;
    private MediaPlayer notePlayer;
    private String playingNoteId;
    private final Runnable updateNoteClock = new Runnable() {
        @Override public void run() {
            if (!noteRecording) return;
            refreshNoteRow();
            mainHandler.postDelayed(this, 250);
        }
    };
    private String activeChatId = "";

    public static void start(@NonNull Context context) {
        if (!FloatingAiPreference.enabled(context) || !FloatingAiPreference.hasPermission(context)) return;
        try {
            ContextCompat.startForegroundService(context,
                    new Intent(context, StudyOverlayBubbleService.class));
        } catch (RuntimeException ignored) { }
    }

    public static void stop(@NonNull Context context) {
        context.stopService(new Intent(context, StudyOverlayBubbleService.class));
    }

    @Override public void onCreate() {
        super.onCreate();
        createChannel();
        PendingIntent toggle = PendingIntent.getService(this, 71,
                new Intent(this, StudyOverlayBubbleService.class).setAction(ACTION_TOGGLE),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        overlayNotification = new NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("AI Study Assistant")
                .setContentText("Tap to open the floating study panel")
                .setContentIntent(toggle).setOngoing(true).build();
        setMicrophoneForeground(false);
        if (!signedIn() || (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this))) {
            stopSelf();
            return;
        }
        tutorClient = new FirebaseStudyTutorClient(this);
        questionImageBitmapLoader = new QuestionImageBitmapLoader(this);
        sharedHistory = new com.tridev.studysaathi.data.ai.SharedAiHistory(this);
        loadChats();
        OverlayVoiceNoteFile.removeStaleDrafts(this);
        showBubble();
    }

    private void setMicrophoneForeground(boolean enabled) {
        if (Build.VERSION.SDK_INT >= 34) {
            int type = android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE;
            if (enabled) type |= android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
            startForeground(47021, overlayNotification, type);
        } else if (Build.VERSION.SDK_INT >= 30) {
            startForeground(47021, overlayNotification, enabled
                    ? android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE : 0);
        } else {
            startForeground(47021, overlayNotification);
        }
        microphoneForeground = enabled;
    }

    private void showBubble() {
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        bubble = text("AI", 12, Color.WHITE);
        bubble.setGravity(Gravity.CENTER);
        bubble.setElevation(dp(9));
        bubble.setAlpha(savedAlpha());
        GradientDrawable background = rounded(Color.rgb(42, 82, 200),
                Color.argb(170, 220, 237, 255), 30);
        background.setShape(GradientDrawable.OVAL);
        bubble.setBackground(background);
        bubbleParams = new WindowManager.LayoutParams(dp(52), dp(52), overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        bubbleParams.gravity = Gravity.TOP | Gravity.START;
        bubbleParams.x = getResources().getDisplayMetrics().widthPixels - dp(64);
        bubbleParams.y = Math.round(getResources().getDisplayMetrics().heightPixels * .62f);
        bubble.setOnTouchListener(new BubbleTouch());
        bubble.setOnLongClickListener(v -> {
            setBubbleAlpha(bubble.getAlpha() > .55f ? .3f : .8f);
            return true;
        });
        windowManager.addView(bubble, bubbleParams);
        pulse = ObjectAnimator.ofFloat(bubble, View.SCALE_X, 1f, 1.05f, 1f);
        pulse.setDuration(1900L);
        pulse.setRepeatCount(ValueAnimator.INFINITE);
        pulse.start();
    }

    private void togglePanel() {
        if (panel == null) showPanel(); else removePanel();
    }

    private void showPanel() {
        verifiedPanelOwner = 0;
        panel = new FrameLayout(this);
        panel.setBackground(pastelPanelBackground());
        panel.setClipToOutline(true);
        panel.setElevation(dp(16));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(12), dp(8), dp(12), dp(8));
        panel.addView(body, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView history = headerAction("☰");
        header.addView(history);
        TextView title = text("✦ Study Saathi AI", 16, Color.rgb(25, 47, 91));
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout heading = new LinearLayout(this);
        heading.setOrientation(LinearLayout.VERTICAL);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setPadding(dp(5), 0, 0, 0);
        heading.addView(title, matchWrap());
        status = text("इस screen के बारे में पूछें • General Studies", 10, 0xff535e75);
        status.setSingleLine(true);
        status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        heading.addView(status, matchWrap());
        header.addView(heading, new LinearLayout.LayoutParams(0, dp(38), 1));
        TextView minimize = headerAction("—");
        TextView close = headerAction("×");
        TextView size = headerAction("Aa");
        size.setContentDescription("चैट का फ़ॉन्ट साइज़");
        header.addView(size);
        TextView notesButton = headerAction("▤");
        notesButton.setContentDescription("Floating Study Notes");
        header.addView(notesButton);
        notesButton.setOnClickListener(v -> { if (panel == null || !hasReadyScope() || !canSelectScope()) return; FloatingStudyNotesPanel.open(this, panel, scopeSheet.selection(), () -> hasReadyScope() && canSelectScope()); });
        size.setOnClickListener(v -> StudyChatControls.showTextSize(v, this::refreshChatTextSize));
        header.addView(minimize);
        header.addView(close);
        body.addView(header);

        scopeSheet = new UniversalStudyScopeBar(this);
        LinearLayout.LayoutParams scopeParams = matchWrap();
        scopeParams.topMargin = dp(5);
        body.addView(scopeSheet, scopeParams);

        conversation = new ScrollView(this);
        conversation.setFillViewport(true);
        transcript = new LinearLayout(this);
        transcript.setOrientation(LinearLayout.VERTICAL);
        transcript.setGravity(Gravity.BOTTOM);
        transcript.setPadding(dp(3), dp(6), dp(3), dp(5));
        conversation.addView(transcript);
        body.addView(conversation, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout tools = actionRow();
        Button simpler = actionButton("आसान बताओ", Color.rgb(237, 245, 255), Color.rgb(201, 218, 246));
        Button example = actionButton("उदाहरण", Color.rgb(237, 250, 241), Color.rgb(203, 230, 213));
        Button visual = actionButton("चित्र", Color.rgb(255, 248, 233), Color.rgb(239, 223, 186));
        Button quiz = actionButton("टेस्ट करो", Color.rgb(245, 239, 255), Color.rgb(225, 212, 247));
        for (Button action : new Button[]{simpler, example, visual, quiz}) {
            LinearLayout.LayoutParams button = weightedButton();
            button.rightMargin = dp(3);
            tools.addView(action, button);
        }
        body.addView(tools);

        question = new OverlayQuestionEditText(this);
        composer = new OverlayComposerView(this, question);
        attachments = new StudyChatControls.Attachments(composer.attach,
                () -> launchAttachmentPicker(false, true),
                () -> launchAttachmentPicker(false, false),
                () -> launchAttachmentPicker(true, false), this::startVoiceNote,
                this::removeComposerAttachment);
        photoPreview = new StudyChatControls.PhotoPreview(this, this::removeComposerAttachment);
        body.addView(photoPreview, matchWrap());
        documentPreview = new com.tridev.studysaathi.ui.widget.StructuredOcrAttachmentPreview(this);
        body.addView(documentPreview, matchWrap());
        body.addView(attachments, matchWrap());
        attachments.setVisibilityListener(visible -> tools.setVisibility(visible ? View.GONE : View.VISIBLE));
        body.addView(composer, matchWrap());
        composer.attach.setOnClickListener(v -> {
            if (!hasReadyScope() || asking || dictating || attachmentLoading) return;
            hideKeyboard();
            attachments.toggle(pendingQuestionImage != null || pendingDocument != null);
        });
        refreshChatTextSize();
        question.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                refreshComposer();
            }
            @Override public void afterTextChanged(Editable value) {}
        });
        question.setOnEditorActionListener((field, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEND
                    && (event == null || event.getKeyCode() != android.view.KeyEvent.KEYCODE_ENTER
                    || event.getAction() != android.view.KeyEvent.ACTION_DOWN)) return false;
            if (dictating) endDictation(true, false);
            askQuestion();
            return true;
        });
        composer.microphone.setOnClickListener(view -> launchVoiceInput());
        composer.send.setOnClickListener(view -> {
            if (dictating) endDictation(true, false);
            askQuestion();
        });
        composer.cancel.setOnClickListener(view -> endDictation(true, true));
        composer.stop.setOnClickListener(view -> stopDictation());
        noteRow = new OverlayVoiceNoteView(this);
        noteRow.setBackground(rounded(Color.WHITE, Color.rgb(181, 202, 234), 18));
        LinearLayout.LayoutParams noteParams = matchWrap();
        noteParams.topMargin = dp(5);
        body.addView(noteRow, noteParams);
        noteRow.remove.setOnClickListener(view -> clearVoiceNote());
        noteRow.stop.setOnClickListener(view -> stopVoiceNote());
        noteRow.play.setOnClickListener(view -> {
            if (draftNoteId != null && noteReady) playVoiceNote(draftNoteId, true);
        });
        noteRow.send.setOnClickListener(view -> sendVoiceNote());
        refreshNoteRow();
        refreshComposer();
        transcript.setVisibility(View.INVISIBLE);

        addCornerHint("⌜", Gravity.START | Gravity.TOP);
        addCornerHint("⌝", Gravity.END | Gravity.TOP);
        addCornerHint("⌞", Gravity.START | Gravity.BOTTOM);
        addCornerHint("⌟", Gravity.END | Gravity.BOTTOM);

        installHistoryDrawer();

        history.setOnClickListener(v -> showHistoryDrawer());
        minimize.setOnClickListener(v -> removePanel());
        close.setOnClickListener(v -> removePanel());
        title.setOnTouchListener(new PanelDragTouch());
        question.setOnClickListener(v -> { attachments.close(); showKeyboard(); });
        simpler.setOnClickListener(v -> submitQuickPrompt(
                "पिछले उत्तर को और आसान भाषा में समझाओ।"));
        example.setOnClickListener(v -> submitQuickPrompt(
                "पिछले उत्तर का आसान रोज़मर्रा का उदाहरण दो।"));
        visual.setOnClickListener(v -> submitQuickPrompt(
                "पिछले उत्तर को सरल चित्र या step-by-step diagram से समझाओ।"));
        quiz.setOnClickListener(v -> submitQuickPrompt(
                "पिछले विषय पर एक छोटा सवाल पूछो। अभी उत्तर मत बताना।"));
        panel.setOnTouchListener(this::resizeFromCorners);

        int width = getResources().getDisplayMetrics().widthPixels;
        int height = getResources().getDisplayMetrics().heightPixels;
        int savedWidth = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getInt(KEY_PANEL_WIDTH, dp(375));
        int savedHeight = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getInt(KEY_PANEL_HEIGHT, dp(520));
        panelParams = new WindowManager.LayoutParams(
                Math.max(dp(285), Math.min(width - dp(16), savedWidth)),
                Math.max(dp(360), Math.min(height - dp(50), savedHeight)), overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        panelParams.gravity = Gravity.TOP | Gravity.START;
        int defaultX = Math.max(dp(12), width - panelParams.width - dp(12));
        panelParams.x = Math.max(0, Math.min(width - panelParams.width,
                getSharedPreferences(PREFS, MODE_PRIVATE).getInt(KEY_PANEL_X, defaultX)));
        panelParams.y = Math.max(dp(24), Math.min(height - dp(80),
                getSharedPreferences(PREFS, MODE_PRIVATE).getInt(KEY_PANEL_Y, dp(70))));
        panelParams.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        dismissLayer = new View(this);
        dismissLayer.setBackgroundColor(Color.argb(35, 11, 22, 51));
        dismissLayer.setOnClickListener(v -> removePanel());
        WindowManager.LayoutParams dismissParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        windowManager.addView(dismissLayer, dismissParams);
        panel.setFocusableInTouchMode(true);
        panel.setOnKeyListener((view, keyCode, event) -> {
            if (keyCode == android.view.KeyEvent.KEYCODE_BACK
                    && event.getAction() == android.view.KeyEvent.ACTION_UP) {
                if (attachments.getVisibility() == View.VISIBLE) {
                    attachments.close();
                    return true;
                }
                if (dictating) {
                    endDictation(true, true);
                    return true;
                }
                if (draftNoteId != null) {
                    clearVoiceNote();
                    return true;
                }
                if (historyDrawer != null
                        && historyDrawer.getVisibility() == View.VISIBLE) {
                    hideHistoryDrawer();
                    return true;
                }
                removePanel();
                return true;
            }
            return false;
        });
        preferredPanelY = panelParams.y;
        preferredPanelHeight = panelParams.height;
        imeAdjusted = false;
        windowManager.addView(panel, panelParams);
        panel.getViewTreeObserver().addOnGlobalLayoutListener(this::fitAboveKeyboard);
        panel.requestFocus();
        scrollToLatest();
        final FrameLayout openedPanel = panel;
        new StudentProfileRepository(this).getActiveProfile(new StudentProfileRepository.SingleProfileCallback() {
            @Override public void onSuccess(@Nullable StudentProfileEntity profile) {
                if (panel != openedPanel || scopeSheet == null) return;
                if (profile == null) {
                    status.setText("विद्यार्थी प्रोफ़ाइल उपलब्ध नहीं है।"); return;
                }
                OverlayChat active = currentChat();
                OverlayStudyScope.Selection initial = active.owner() == profile.getProfileId() && active.scope.profileId == profile.getProfileId()
                        && !sharedHistory.isDeleted(active.id) ? active.scope :
                        new OverlayStudyScope.Selection(profile.getProfileId(), 0, "General Studies", 0, "");
                bindPanelScope(initial);
            }
            @Override public void onError(@NonNull Exception error) {
                if (panel == openedPanel && status != null) status.setText("विद्यार्थी प्रोफ़ाइल जाँची नहीं जा सकी।");
            }
        });
    }

    private void bindPanelScope(OverlayStudyScope.Selection initial) {
        if (scopeSheet == null) return;
        verifiedPanelOwner = 0;
        if (transcript != null) transcript.setVisibility(View.INVISIBLE);
        scopeSheet.open(initial, this::applyPanelScope, error -> {
            if (status != null) status.setText(error);
            refreshComposer();
        }, this::onPanelScopeLoading);
        refreshComposer();
    }

    private void onPanelScopeLoading() {
        verifiedPanelOwner = 0;
        if (transcript != null) transcript.setVisibility(View.INVISIBLE);
        if (question != null) question.setText("");
        clearAttachment();
        if (status != null) status.setText("विद्यार्थी / विषय लोड हो रहे हैं…");
        refreshComposer();
    }

    private void applyPanelScope(OverlayStudyScope.Selection selected) {
        if (panel == null || selected.profileId <= 0) return;
        verifiedPanelOwner = selected.profileId;
        OverlayChat active = currentChat();
        if (!UniversalScopePolicy.sameSession(selected.profileId, selected.subjectId, selected.chapterId,
                active.owner(), active.scope.subjectId, active.scope.chapterId)
                || active.scope.profileId != selected.profileId || sharedHistory.isDeleted(active.id)) {
            createChat(selected, false);
        } else {
            transcript.setVisibility(View.VISIBLE);
            renderTranscript();
        }
        refreshStudyScope();
        refreshComposer();
    }

    private boolean canSelectScope() {
        return !asking && !dictating && draftNoteId == null && !attachmentPickerOpen && !attachmentLoading;
    }

    private boolean hasReadyScope() {
        if (scopeSheet == null || verifiedPanelOwner <= 0) return false;
        OverlayStudyScope.Selection selected = scopeSheet.selection();
        OverlayChat chat = currentChat();
        return selected.profileId == verifiedPanelOwner && UniversalScopePolicy.canSend(
                scopeSheet.isReady(), selected.profileId, selected.subjectId, selected.chapterId,
                chat.owner(), chat.scope.subjectId, chat.scope.chapterId);
    }

    private void refreshComposer() {
        if (composer == null || question == null) return;
        boolean hasMessage = !question.getText().toString().trim().isEmpty()
                || pendingQuestionImage != null || pendingDocument != null;
        photoPreview.show(pendingQuestionImage, asking || dictating);
        if (documentPreview != null) documentPreview.show(pendingDocument == null ? null : pendingDocument.name, pendingDocument == null ? null : pendingDocument.text, asking || dictating);
        if (scopeSheet != null) scopeSheet.setInteractionEnabled(canSelectScope());
        composer.render(dictating, hasMessage, asking || attachmentLoading || !hasReadyScope());
    }

    private void scrollToLatest() {
        ScrollView view = conversation;
        if (view != null) view.post(() -> {
            if (conversation == view && transcript != null) {
                view.scrollTo(0, Math.max(0, transcript.getHeight() - view.getHeight()));
            }
        });
    }

    private void fitAboveKeyboard() {
        if (panel == null || panelParams == null || resizeCorner != 0) return;
        Rect visible = new Rect();
        panel.getWindowVisibleDisplayFrame(visible);
        int bottom = visible.bottom;
        WindowInsets insets = panel.getRootWindowInsets();
        boolean keyboard = insets != null && Build.VERSION.SDK_INT >= 30
                && insets.isVisible(WindowInsets.Type.ime());
        int displayHeight = getResources().getDisplayMetrics().heightPixels;
        if (keyboard && Build.VERSION.SDK_INT >= 30) {
            bottom = Math.min(bottom, displayHeight - insets.getInsets(WindowInsets.Type.ime()).bottom);
        }
        keyboard |= question.hasFocus() && bottom > 0 && displayHeight - bottom > dp(100);
        if (!keyboard && !imeAdjusted) return;
        int y = keyboard
                ? Math.min(preferredPanelY, Math.max(dp(22), bottom - dp(216)))
                : preferredPanelY;
        int height = keyboard ? Math.min(preferredPanelHeight, Math.max(dp(120), bottom - y - dp(7)))
                : preferredPanelHeight;
        imeAdjusted = keyboard;
        if (height != panelParams.height || y != panelParams.y) {
            panelParams.height = height;
            panelParams.y = y;
            windowManager.updateViewLayout(panel, panelParams);
            scrollToLatest();
        }
    }

    private void refreshChatTextSize() {
        if (question != null) question.setTextSize(StudyChatControls.textSize(this));
        renderTranscript();
    }

    private void startVoiceNote() {
        if (!hasReadyScope() || asking || dictating || draftNoteId != null) return;
        hideKeyboard();
        releaseNotePlayer();
        String id = OverlayVoiceNoteFile.newId();
        draftNoteId = id;
        refreshNoteRow();
        ResultReceiver events = new ResultReceiver(mainHandler) {
            @Override protected void onReceiveResult(int code, Bundle data) {
                boolean current = id.equals(draftNoteId) && panel != null;
                if (code == OverlayVoiceNoteActivity.CONNECTED) {
                    ResultReceiver controls = data == null ? null : BundleCompat.getParcelable(data,
                            OverlayVoiceNoteActivity.EXTRA_CONTROLS, ResultReceiver.class);
                    if (current) noteControls = controls;
                    else if (controls != null) controls.send(OverlayVoiceNoteActivity.CANCEL, null);
                    return;
                }
                if (!current) {
                    if (code == OverlayVoiceNoteActivity.READY) {
                        OverlayVoiceNoteFile.draft(StudyOverlayBubbleService.this, id).delete();
                    }
                    return;
                }
                if (code == OverlayVoiceNoteActivity.STARTED) {
                    noteRecording = true;
                    noteStartedAt = SystemClock.elapsedRealtime();
                    mainHandler.post(updateNoteClock);
                } else if (code == OverlayVoiceNoteActivity.READY) {
                    noteRecording = false;
                    noteReady = true;
                    noteDuration = data == null ? 0 : data.getLong(OverlayVoiceNoteActivity.EXTRA_DURATION);
                    mainHandler.removeCallbacks(updateNoteClock);
                    refreshNoteRow();
                } else if (code == OverlayVoiceNoteActivity.FAILED) {
                    clearVoiceNote();
                    status.setText("वॉइस नोट रिकॉर्ड नहीं हुआ। माइक की अनुमति जाँचें और फिर कोशिश करें।");
                }
            }
        };
        try {
            startActivity(new Intent(this, OverlayVoiceNoteActivity.class)
                    .putExtra(OverlayVoiceNoteActivity.EXTRA_ID, id)
                    .putExtra(OverlayVoiceNoteActivity.EXTRA_EVENTS, events)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException error) {
            clearVoiceNote();
            status.setText("वॉइस रिकॉर्डिंग अभी उपलब्ध नहीं है।");
        }
    }

    private void stopVoiceNote() {
        if (!noteRecording || noteStopping || noteControls == null) return;
        noteStopping = true;
        noteControls.send(OverlayVoiceNoteActivity.STOP, null);
        refreshNoteRow();
    }

    private void refreshNoteRow() {
        if (noteRow == null || composer == null) return;
        boolean visible = draftNoteId != null;
        if (scopeSheet != null) scopeSheet.setInteractionEnabled(canSelectScope());
        noteRow.setVisibility(visible ? View.VISIBLE : View.GONE);
        composer.setVisibility(visible ? View.GONE : View.VISIBLE);
        if (visible) {
            noteRow.render(noteReady, noteRecording, draftNoteId.equals(playingNoteId),
                    noteRecording ? OverlayVoiceNoteFile.elapsed(noteStartedAt) : noteDuration);
            noteRow.stop.setEnabled(!noteStopping);
        }
    }

    private void clearVoiceNote() {
        String id = draftNoteId;
        draftNoteId = null;
        if (noteControls != null && !noteReady) {
            noteControls.send(OverlayVoiceNoteActivity.CANCEL, null);
        }
        if (id != null && id.equals(playingNoteId)) releaseNotePlayer();
        if (id != null && noteReady) OverlayVoiceNoteFile.draft(this, id).delete();
        noteControls = null;
        noteReady = false;
        noteRecording = false;
        noteStopping = false;
        noteDuration = 0;
        mainHandler.removeCallbacks(updateNoteClock);
        refreshNoteRow();
    }

    private void playVoiceNote(String id, boolean draft) {
        if (id.equals(playingNoteId)) {
            releaseNotePlayer();
            refreshNoteRow();
            if (transcript != null) renderTranscript(false);
            return;
        }
        releaseNotePlayer();
        File file = draft ? OverlayVoiceNoteFile.draft(this, id) : OverlayVoiceNoteFile.sent(this, id);
        MediaPlayer player = new MediaPlayer();
        notePlayer = player;
        playingNoteId = id;
        try {
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            player.setDataSource(file.getAbsolutePath());
            player.setOnPreparedListener(ready -> {
                if (notePlayer == ready) {
                    try { ready.start(); }
                    catch (RuntimeException error) { finishNotePlayback(ready, true); }
                }
            });
            player.setOnCompletionListener(complete -> finishNotePlayback(complete, false));
            player.setOnErrorListener((failed, what, extra) -> {
                finishNotePlayback(failed, true);
                return true;
            });
            player.prepareAsync();
        } catch (IOException | RuntimeException error) {
            finishNotePlayback(player, true);
        }
        refreshNoteRow();
        if (transcript != null) renderTranscript(false);
    }

    private void finishNotePlayback(MediaPlayer player, boolean failed) {
        if (notePlayer != player) return;
        releaseNotePlayer();
        refreshNoteRow();
        if (transcript != null) renderTranscript(false);
        if (failed && status != null) status.setText("वॉइस नोट चल नहीं सका।");
    }

    private void releaseNotePlayer() {
        if (notePlayer != null) {
            notePlayer.release();
            notePlayer = null;
        }
        playingNoteId = null;
    }

    private void sendVoiceNote() {
        if (!noteReady || asking || draftNoteId == null) return;
        String id = draftNoteId;
        long duration = noteDuration;
        releaseNotePlayer();
        byte[] audio;
        try {
            audio = OverlayVoiceNoteFile.commit(this, id);
        } catch (IOException error) {
            status.setText("वॉइस नोट सेव नहीं हो सका। फिर कोशिश करें।");
            refreshNoteRow();
            return;
        }
        clearVoiceNote();
        askQuestion(id, duration, audio);
    }

    private void installHistoryDrawer() {
        historyScrim = new View(this);
        historyScrim.setBackgroundColor(Color.argb(45, 12, 25, 52));
        historyScrim.setVisibility(View.GONE);
        historyScrim.setOnClickListener(v -> hideHistoryDrawer());
        panel.addView(historyScrim, new FrameLayout.LayoutParams(-1, -1));

        historyDrawer = new LinearLayout(this);
        historyDrawer.setOrientation(LinearLayout.VERTICAL);
        historyDrawer.setPadding(dp(10), dp(8), dp(10), dp(8));
        historyDrawer.setBackground(rounded(Color.rgb(250, 252, 255),
                Color.rgb(186, 205, 238), 22));
        historyDrawer.setElevation(dp(22));
        historyDrawer.setVisibility(View.GONE);

        LinearLayout drawerHeader = new LinearLayout(this);
        drawerHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView drawerTitle = text("Chat History", 16, Color.rgb(28, 54, 105));
        drawerTitle.setTypeface(drawerTitle.getTypeface(), android.graphics.Typeface.BOLD);
        drawerHeader.addView(drawerTitle, new LinearLayout.LayoutParams(0, dp(36), 1));
        TextView newChat = text("+ नई चैट", 13, 0xff234d8b);
        newChat.setGravity(Gravity.CENTER); newChat.setSingleLine(true);
        drawerHeader.addView(newChat, new LinearLayout.LayoutParams(dp(76), dp(36)));
        TextView appearance = text("⚙", 21, 0xff294e82);
        appearance.setGravity(Gravity.CENTER); appearance.setContentDescription("Appearance Settings");
        drawerHeader.addView(appearance, new LinearLayout.LayoutParams(dp(30), dp(36)));
        TextView closeHistory = text("×", 24, 0xff294e82);
        closeHistory.setGravity(Gravity.CENTER); closeHistory.setContentDescription("Close chat history");
        drawerHeader.addView(closeHistory, new LinearLayout.LayoutParams(dp(30), dp(36)));
        historyDrawer.addView(drawerHeader, matchWrap());
        closeHistory.setOnClickListener(v -> hideHistoryDrawer());
        newChat.setOnClickListener(v -> startNewChat());
        appearance.setOnClickListener(v -> showBubbleAppearance(appearance));

        historySearch = new EditText(this);
        historySearch.setSingleLine(true);
        historySearch.setTextSize(13);
        historySearch.setHint("बातचीत खोजें...");
        historySearch.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_study_history_search, 0, 0, 0);
        historySearch.setCompoundDrawablePadding(dp(6));
        historySearch.setPadding(dp(10), 0, dp(10), 0);
        historySearch.setBackground(CompactChatPopup.shape(this, 0xffedf3fa, Color.TRANSPARENT, 9));
        historyDrawer.addView(historySearch, new LinearLayout.LayoutParams(-1, dp(35)));
        historySearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence v,int a,int c,int f) {}
            @Override public void onTextChanged(CharSequence v,int a,int b,int c) { refreshHistoryList(); }
            @Override public void afterTextChanged(Editable v) {}
        });

        ScrollView historyScroll = new ScrollView(this);
        historyList = new LinearLayout(this);
        historyList.setOrientation(LinearLayout.VERTICAL);
        historyScroll.addView(historyList);
        LinearLayout.LayoutParams historyParams = new LinearLayout.LayoutParams(-1, 0, 1);
        historyParams.topMargin = dp(3);
        historyDrawer.addView(historyScroll, historyParams);

        FrameLayout.LayoutParams drawerParams = new FrameLayout.LayoutParams(
                Math.min(dp(340), getResources().getDisplayMetrics().widthPixels - dp(24)),
                -1,
                Gravity.START);
        panel.addView(historyDrawer, drawerParams);
        refreshHistoryList();
    }

    private void dismissHistoryPopup() {
        if (historyPopup != null) { historyPopup.dismiss(); historyPopup = null; }
    }

    private void showBubbleAppearance(View anchor) {
        dismissHistoryPopup();
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL); content.setPadding(dp(10), dp(8), dp(10), dp(8));
        content.setBackground(CompactChatPopup.shape(this, 0xfffcfdff, 0xffc5d7ef, 12));
        TextView title = text("Bubble transparency", 13, 0xff253957);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        content.addView(title, matchWrap());
        LinearLayout slider = new LinearLayout(this); slider.setGravity(Gravity.CENTER_VERTICAL);
        slider.addView(text("20%", 11, 0xff536782));
        SeekBar alpha = new SeekBar(this);
        alpha.setMax(80); alpha.setProgress(Math.round(savedAlpha() * 100) - 20);
        slider.addView(alpha, new LinearLayout.LayoutParams(0, dp(38), 1));
        TextView value = text(Math.round(savedAlpha() * 100) + "%", 12, 0xff2454a7);
        slider.addView(value);
        content.addView(slider, matchWrap());
        alpha.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int v, boolean user) {
                value.setText((v + 20) + "%"); if (user) setBubbleAlpha((v + 20) / 100f);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        PopupWindow popup = new PopupWindow(content, Math.min(dp(246), historyDrawer.getWidth() - dp(12)), -2, true);
        popup.setBackgroundDrawable(CompactChatPopup.shape(this, Color.WHITE, Color.TRANSPARENT, 12));
        popup.setElevation(dp(8)); popup.setOutsideTouchable(true);
        historyPopup = popup;
        popup.showAsDropDown(anchor, 0, dp(2), Gravity.END);
    }

    private void showHistoryDrawer() {
        if (!canSelectScope() || !hasReadyScope() || historyDrawer == null) return;
        hideKeyboard();
        historyProfileId = verifiedPanelOwner;
        historyFilter = currentChat().scope;
        // Import only known-owner chats for the selected Universal profile.
        for (OverlayChat chat : chats) {
            if (chat.owner() == historyProfileId && !sharedHistory.isDeleted(chat.id) && sharedHistory.get(chat.id) == null) saveShared(chat);
        }
        historySearch.setText("");
        historyScrim.setVisibility(View.VISIBLE);
        historyDrawer.setVisibility(View.VISIBLE);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) historyDrawer.getLayoutParams();
        lp.width = Math.min(dp(340), panel.getWidth() - dp(12));
        historyDrawer.setLayoutParams(lp);
        refreshHistoryList();
    }

    private void hideHistoryDrawer() {
        if (historyDrawer == null || historyDrawer.getVisibility() != View.VISIBLE) return;
        dismissHistoryPopup();
        historyDrawer.setVisibility(View.GONE);
        historyScrim.setVisibility(View.GONE);
    }

    private List<JSONObject> filteredHistory() {
        if (historyProfileId <= 0 || sharedHistory == null) return java.util.Collections.emptyList();
        return sharedHistory.list(historyProfileId, historyFilter.subjectId, historyFilter.chapterId,
                historyFilter.subjectId > 0 ? historyFilter.subject : "",
                historyFilter.chapterId > 0 ? historyFilter.chapter : "",
                historySearch == null ? "" : historySearch.getText().toString());
    }

    private void refreshHistoryList() {
        if (historyList == null) return;
        historyList.removeAllViews();
        List<JSONObject> entries = filteredHistory();
        for (String group : new String[]{"आज", "कल", "पुरानी चैट"}) {
            boolean headerAdded = false;
            for (JSONObject data : entries) {
                if (!group.equals(com.tridev.studysaathi.data.ai.SharedAiHistory.dateGroup(data.optLong("updated")))) continue;
                if (!headerAdded) {
                    TextView header = text(group, 11, 0xff506681);
                    header.setPadding(dp(4), dp(5), 0, dp(4));
                    historyList.addView(header, matchWrap());
                    headerAdded = true;
                }
                LinearLayout row = new LinearLayout(this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(9), dp(5), dp(5), dp(5));
                row.setBackground(rounded(data.optString("id").equals(activeChatId) ? 0xffe6efff : Color.WHITE, 0xffd5e0f4, 13));
                LinearLayout detail = new LinearLayout(this);
                detail.setOrientation(LinearLayout.VERTICAL);
                TextView title = text((data.optBoolean("pinned") ? "📌 " : "") + data.optString("title"), 13, 0xff304163);
                title.setMaxLines(1); title.setEllipsize(android.text.TextUtils.TruncateAt.END);
                detail.addView(title, matchWrap());
                detail.addView(text(data.optString("subject") + (data.optString("chapter").isEmpty() ? "" : " · " + data.optString("chapter")), 10, 0xff536b88), matchWrap());
                row.addView(detail, new LinearLayout.LayoutParams(0, -2, 1));
                TextView menu = text("⋮", 20, 0xff214e80);
                menu.setGravity(Gravity.CENTER);
                menu.setContentDescription("Chat options");
                row.addView(menu, new LinearLayout.LayoutParams(dp(32), dp(38)));
                LinearLayout.LayoutParams params = matchWrap(); params.bottomMargin = dp(5);
                historyList.addView(row, params);
                detail.setOnClickListener(v -> openSharedChat(data));
                menu.setOnClickListener(v -> showHistoryOptions(menu, data));
            }
        }
        if (entries.isEmpty()) historyList.addView(text(historyProfileId == 0
                ? "विद्यार्थी प्रोफ़ाइल लोड हो रही है…" : "इस विषय या अध्याय की कोई बातचीत नहीं मिली।", 12, 0xff536b88));
    }

    private void showHistoryOptions(View anchor, JSONObject data) {
        if (data.optLong("owner") != historyProfileId) return;
        final long owner = historyProfileId;
        dismissHistoryPopup();
        historyPopup = CompactChatPopup.show(anchor, historyDrawer, java.util.Arrays.asList(
                data.optBoolean("pinned") ? "Unpin" : "Pin conversation", "Rename", "Delete"),
                historyDrawer.getWidth() - dp(20), option -> {
            if (historyDrawer == null || owner != historyProfileId || owner != verifiedPanelOwner
                    || historyDrawer.getVisibility() != View.VISIBLE) return;
            if (option == 0) {
                try { data.put("pinned", !data.optBoolean("pinned")); sharedHistory.save(data); } catch (JSONException ignored) {}
                refreshHistoryList();
            } else if (option == 1) {
                refreshHistoryList();
                EditText rename = new EditText(this);
                rename.setSingleLine(true); rename.setText(data.optString("title"));
                rename.setSelectAllOnFocus(true);
                historyList.addView(rename, 0, new LinearLayout.LayoutParams(-1, dp(40)));
                rename.setImeOptions(EditorInfo.IME_ACTION_DONE); rename.requestFocus();
                ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(rename, InputMethodManager.SHOW_IMPLICIT);
                rename.setOnEditorActionListener((v, action, event) -> {
                    if (action != EditorInfo.IME_ACTION_DONE) return false;
                    String name = rename.getText().toString().trim();
                    if (owner == historyProfileId && owner == verifiedPanelOwner && !name.isEmpty()) {
                        try { data.put("title", name); sharedHistory.save(data); } catch (JSONException ignored) {}
                    }
                    ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(rename.getWindowToken(), 0);
                    refreshHistoryList(); return true;
                });
            } else {
                refreshHistoryList();
                TextView confirm = text("Delete conversation?  ·  Confirm", 13, 0xffa43a40);
                confirm.setPadding(dp(8), dp(10), dp(8), dp(10));
                historyList.addView(confirm, 0);
                confirm.setOnClickListener(v -> {
                    if (owner != historyProfileId || owner != verifiedPanelOwner) return;
                    String id = data.optString("id");
                    sharedHistory.delete(owner, id);
                    chats.removeIf(chat -> chat.id.equals(id));
                    if (id.equals(activeChatId)) createChat(historyFilter, false);
                    saveChats(); refreshHistoryList();
                });
            }
        });
    }

    private void startNewChat() {
        if (!hasReadyScope() || historyFilter.profileId != verifiedPanelOwner || asking) return;
        createChat(historyFilter, true);
        hideHistoryDrawer();
    }

    private void createChat(OverlayStudyScope.Selection selection, boolean keyboard) {
        clearVoiceNote(); releaseNotePlayer(); endDictation(true, true); clearAttachment();
        OverlayChat chat = new OverlayChat(UUID.randomUUID().toString(), "नई चैट", welcomeMessage());
        chat.scope = selection; chat.memoryProfileId = selection.profileId;
        chats.add(0, chat); activeChatId = chat.id;
        saveChats(); if (transcript != null) transcript.setVisibility(View.VISIBLE); renderTranscript();
        if (question != null) question.setText("");
        if (keyboard) showKeyboard();
    }

    private void openSharedChat(JSONObject data) {
        if (asking || !hasReadyScope() || data.optLong("owner") != historyProfileId || historyProfileId != verifiedPanelOwner) return;
        String id = data.optString("id");
        OverlayChat chat = null;
        for (OverlayChat old : chats) if (old.id.equals(id)) { chat = old; break; }
        if (chat == null) { chat = new OverlayChat(id, data.optString("title"), data.optString("content")); chats.add(0, chat); }
        chat.title = data.optString("title"); chat.content = data.optString("content");
        chat.scope = new OverlayStudyScope.Selection(historyProfileId, data.optLong("subjectId"),
                data.optString("subject"), data.optLong("chapterId"), data.optString("chapter"));
        chat.memoryProfileId = historyProfileId; chat.memory = data.optString("memory"); chat.updated = data.optLong("updated");
        historyFilter = chat.scope;
        activeChatId = chat.id;
        if (transcript != null) transcript.setVisibility(View.VISIBLE);
        clearVoiceNote(); releaseNotePlayer(); endDictation(true, true); clearAttachment();
        if (question != null) question.setText("");
        saveChats(); hideHistoryDrawer(); bindPanelScope(chat.scope);
    }

    private void saveShared(OverlayChat chat) {
        if (chat.owner() <= 0 || sharedHistory == null || sharedHistory.isDeleted(chat.id) || "नई चैट".equals(chat.title)) return;
        try {
            JSONObject old = sharedHistory.get(chat.id);
            JSONObject data = new JSONObject().put("id", chat.id).put("owner", chat.owner())
                    .put("subjectId", chat.scope.subjectId).put("chapterId", chat.scope.chapterId)
                    .put("subject", chat.scope.subject).put("chapter", chat.scope.chapter)
                    .put("title", chat.title).put("content", chat.content).put("memory", chat.memory)
                    .put("updated", chat.updated).put("pinned", old != null && old.optBoolean("pinned"));
            sharedHistory.save(data);
        } catch (JSONException ignored) { }
    }

    private void showKeyboard() {
        if (question == null || dictating) return;
        question.setFocusableInTouchMode(true);
        question.requestFocus();
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                .showSoftInput(question, InputMethodManager.SHOW_IMPLICIT);
    }

    private void launchVoiceInput() {
        if (!hasReadyScope() || asking || dictating || question == null) return;
        hideKeyboard();
        originalDraft = question.getText().toString();
        dictating = true;
        voiceStopping = false;
        composer.wave.setVisibility(View.INVISIBLE);
        composer.voiceStatus.setText(R.string.overlay_begin_speaking);
        refreshComposer();
        int generation = ++voiceGeneration;
        ResultReceiver events = new ResultReceiver(new Handler(Looper.getMainLooper())) {
            @Override protected void onReceiveResult(int event, Bundle data) {
                if (event == OverlayVoiceInputActivity.CONNECTED) {
                    ResultReceiver commands = data == null ? null : BundleCompat.getParcelable(data,
                            OverlayVoiceInputActivity.EXTRA_CONTROLS, ResultReceiver.class);
                    if (!dictating || generation != voiceGeneration) {
                        if (commands != null) commands.send(OverlayVoiceInputActivity.CANCEL, null);
                    } else {
                        voiceControls = commands;
                        if (voiceStopping && commands != null) {
                            commands.send(OverlayVoiceInputActivity.STOP, null);
                        }
                    }
                    return;
                }
                if (!dictating || generation != voiceGeneration || question == null) return;
                if (event == OverlayVoiceInputActivity.SPEAKING && !voiceStopping) {
                    composer.wave.setVisibility(View.VISIBLE);
                    composer.wave.setLevel(data == null ? 0f : data.getFloat(OverlayVoiceInputActivity.EXTRA_LEVEL));
                    composer.voiceStatus.setText(R.string.overlay_listening);
                } else if (event == OverlayVoiceInputActivity.SILENT) {
                    composer.wave.setVisibility(View.INVISIBLE);
                    composer.voiceStatus.setText(R.string.overlay_finish_text);
                } else if (event == OverlayVoiceInputActivity.PARTIAL
                        || event == OverlayVoiceInputActivity.COMPLETE) {
                    String speech = data == null ? "" : data.getString(OverlayVoiceInputActivity.EXTRA_TEXT, "");
                    if (!speech.isEmpty()) {
                        question.setText(originalDraft.isEmpty() ? speech : originalDraft + " " + speech);
                        question.setSelection(question.length());
                        refreshComposer();
                    }
                    if (event == OverlayVoiceInputActivity.COMPLETE) endDictation(false, false);
                } else if (event == OverlayVoiceInputActivity.FAILED) {
                    endDictation(false, false);
                    status.setText("आवाज़ नहीं मिली। माइक की अनुमति जाँचें या फिर से बोलें।");
                }
            }
        };
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO)
                == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            try {
                setMicrophoneForeground(true);
                startInlineVoice(generation, events);
                return;
            } catch (RuntimeException error) {
                if (microphoneForeground) setMicrophoneForeground(false);
            }
        }
        try {
            startActivity(new Intent(this, OverlayVoiceInputActivity.class)
                    .putExtra(OverlayVoiceInputActivity.EXTRA_EVENTS, events)
                    .putExtra(OverlayVoiceInputActivity.EXTRA_PROFILE_ID, verifiedPanelOwner)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException error) {
            endDictation(false, true);
            status.setText("बोलकर टाइप करना अभी उपलब्ध नहीं है।");
        }
    }

    private void startInlineVoice(int generation, ResultReceiver events) {
        new StudentProfileRepository(this).getProfileById(verifiedPanelOwner,
                new StudentProfileRepository.SingleProfileCallback() {
                    @Override public void onSuccess(@Nullable StudentProfileEntity profile) {
                        if (!dictating || generation != voiceGeneration) return;
                        if (profile == null || profile.getProfileId() != verifiedPanelOwner) {
                            events.send(OverlayVoiceInputActivity.FAILED, null); return;
                        }
                        inlineDictation = new InlineDictation(StudyOverlayBubbleService.this,
                                new InlineDictation.Listener() {
                                    @Override public void level(float rms) {
                                        Bundle data = new Bundle();
                                        data.putFloat(OverlayVoiceInputActivity.EXTRA_LEVEL, rms);
                                        events.send(OverlayVoiceInputActivity.SPEAKING, data);
                                    }
                                    @Override public void silence() { events.send(OverlayVoiceInputActivity.SILENT, null); }
                                    @Override public void partial(String text) { sendText(OverlayVoiceInputActivity.PARTIAL, text); }
                                    @Override public void complete(String text, boolean failed) {
                                        sendText(failed ? OverlayVoiceInputActivity.FAILED
                                                : OverlayVoiceInputActivity.COMPLETE, text);
                                    }
                                    private void sendText(int event, String text) {
                                        Bundle data = new Bundle();
                                        data.putString(OverlayVoiceInputActivity.EXTRA_TEXT, text);
                                        events.send(event, data);
                                    }
                                });
                        try {
                            inlineDictation.start(profile == null ? "" : profile.getExplanationLanguage());
                            if (voiceStopping) inlineDictation.stop();
                        } catch (RuntimeException error) {
                            events.send(OverlayVoiceInputActivity.FAILED, null);
                        }
                    }
                    @Override public void onError(@NonNull Exception error) { onSuccess(null); }
                });
    }

    private void hideKeyboard() {
        if (question == null) return;
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(question.getWindowToken(), 0);
        question.clearFocus();
    }

    private void stopDictation() {
        if (!dictating || voiceStopping) return;
        voiceStopping = true;
        composer.wave.setVisibility(View.INVISIBLE);
        composer.voiceStatus.setText(R.string.overlay_finish_text);
        if (inlineDictation != null) inlineDictation.stop();
        if (voiceControls != null) voiceControls.send(OverlayVoiceInputActivity.STOP, null);
    }

    private void endDictation(boolean cancelRecognizer, boolean restoreDraft) {
        if (!dictating) return;
        dictating = false;
        voiceStopping = false;
        voiceGeneration++;
        if (cancelRecognizer && voiceControls != null) {
            voiceControls.send(OverlayVoiceInputActivity.CANCEL, null);
        }
        voiceControls = null;
        if (inlineDictation != null) inlineDictation.cancel();
        inlineDictation = null;
        if (microphoneForeground) {
            try { setMicrophoneForeground(false); }
            catch (RuntimeException ignored) { microphoneForeground = false; }
        }
        if (restoreDraft && question != null) {
            question.setText(originalDraft);
            question.setSelection(question.length());
        }
        originalDraft = "";
        refreshComposer();
    }

    private void removeComposerAttachment() {
        clearAttachment();
        status.setText("अटैचमेंट हटा दिया गया।");
        refreshComposer();
    }

    private void launchAttachmentPicker(boolean document, boolean camera) {
        if (!hasReadyScope() || asking || dictating || panel == null || attachmentPickerOpen || attachmentLoading) return;
        hideKeyboard();
        int token = ++attachmentToken;
        attachmentPickerOpen = true;
        refreshComposer();
        ResultReceiver result = new ResultReceiver(mainHandler) {
            @Override protected void onReceiveResult(int code, Bundle data) {
                Uri uri = data == null ? null : BundleCompat.getParcelable(data,
                        OverlayPhotoInputActivity.RESULT_URI, Uri.class);
                boolean releaseDocument = document && data != null
                        && data.getBoolean(OverlayPhotoInputActivity.RESULT_RELEASE_DOCUMENT);
                if (!attachmentPickerOpen || token != attachmentToken) {
                    releaseDocumentGrant(uri, releaseDocument);
                    return;
                }
                restoreAttachmentPanel();
                android.util.Log.i("StudyPhotoFlow", "Floating AI picker returned: "
                        + (uri == null ? "closed" : "attachment"));
                if (uri == null) {
                    if (status != null) status.setText("फोटो या डॉक्यूमेंट चुनना रद्द हुआ।");
                } else if (canAttach(token)) {
                    attachmentLoading = true;
                    refreshComposer();
                    if (document) loadOverlayDocument(uri, token, releaseDocument);
                    else loadOverlayPhoto(uri, token);
                } else {
                    releaseDocumentGrant(uri, releaseDocument);
                }
            }
        };
        android.util.Log.i("StudyPhotoFlow", "Floating AI picker: "
                + (document ? "document" : camera ? "camera" : "gallery"));
        try {
            startActivity(new Intent(this, OverlayPhotoInputActivity.class)
                    .putExtra(OverlayPhotoInputActivity.EXTRA_DOCUMENT_MODE, document)
                    .putExtra(OverlayPhotoInputActivity.EXTRA_CAMERA_MODE, camera)
                    .putExtra(EXTRA_ATTACHMENT_RESULT, result)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            setAttachmentWindowsVisible(false);
        } catch (RuntimeException error) {
            android.util.Log.w("StudyPhotoFlow", "Floating AI picker could not start", error);
            restoreAttachmentPanel();
            status.setText("अटैचमेंट चुनने का विकल्प अभी उपलब्ध नहीं है।");
        }
    }

    private void restoreAttachmentPanel() {
        attachmentPickerOpen = false;
        setAttachmentWindowsVisible(true);
        refreshComposer();
    }

    private void setAttachmentWindowsVisible(boolean visible) {
        int visibility = visible ? View.VISIBLE : View.INVISIBLE;
        if (dismissLayer != null) dismissLayer.setVisibility(visibility);
        if (panel != null) panel.setVisibility(visibility);
        if (bubble != null) bubble.setVisibility(visibility);
    }

    private boolean canAttach(int token) {
        return token == attachmentToken && panel != null && !asking && !dictating;
    }

    private void loadOverlayPhoto(@NonNull Uri uri, int token) {
        status.setText("फोटो तैयार की जा रही है…");
        questionImageBitmapLoader.loadForAi(uri, new QuestionImageBitmapLoader.ImageLoadCallback() {
            @Override public void onSuccess(@NonNull Bitmap bitmap) {
                if (!canAttach(token)) {
                    recycleBitmap(bitmap);
                    return;
                }
                attachmentLoading = false;
                recyclePendingQuestionImage();
                pendingDocument = null;
                pendingQuestionImage = bitmap;
                status.setText("फोटो जुड़ गई • सवाल लिखें या भेजें");
                refreshComposer();
            }

            @Override public void onError(@NonNull Throwable error) {
                if (!canAttach(token)) return;
                attachmentLoading = false;
                android.util.Log.w("StudyPhotoFlow", "Floating AI could not decode the photo", error);
                status.setText("फोटो पढ़ी नहीं जा सकी। दूसरी फोटो चुनें।");
                refreshComposer();
            }
        });
    }

    private void loadOverlayDocument(@NonNull Uri uri, int token, boolean releaseDocument) {
        status.setText("डॉक्यूमेंट पढ़ा जा रहा है…");
        documentExecutor.execute(() -> {
            try {
                OverlayDocumentText document = OverlayDocumentText.read(getContentResolver(), uri);
                mainHandler.post(() -> {
                    if (!canAttach(token)) return;
                    attachmentLoading = false;
                    recyclePendingQuestionImage();
                    pendingDocument = document;
                    status.setText("डॉक्यूमेंट जुड़ा • " + document.name);
                    refreshComposer();
                });
            } catch (Exception error) {
                mainHandler.post(() -> {
                    if (!canAttach(token)) return;
                    attachmentLoading = false;
                    status.setText(error instanceof java.io.IOException
                            ? error.getMessage() : "डॉक्यूमेंट का टेक्स्ट पढ़ा नहीं जा सका।");
                    refreshComposer();
                });
            } finally {
                releaseDocumentGrant(uri, releaseDocument);
            }
        });
    }

    private void releaseDocumentGrant(@Nullable Uri uri, boolean releaseDocument) {
        if (uri == null || !releaseDocument) return;
        try {
            getContentResolver().releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException error) {
            android.util.Log.w("StudyPhotoFlow", "Document read grant was already released", error);
        }
    }

    private void clearAttachment() {
        attachmentLoading = false;
        attachmentToken++;
        recyclePendingQuestionImage();
        pendingDocument = null;
    }

    private void submitQuickPrompt(@NonNull String prompt) {
        if (!hasReadyScope() || asking || draftNoteId != null || attachmentLoading || attachmentPickerOpen) return;
        endDictation(true, false);
        question.setText(prompt);
        askQuestion();
    }

    private boolean resizeFromCorners(View view, MotionEvent event) {
        if (imeAdjusted) return false;
        int edge = dp(32);
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            boolean left = event.getX() <= edge;
            boolean right = event.getX() >= panel.getWidth() - edge;
            boolean top = event.getY() <= edge;
            boolean bottom = event.getY() >= panel.getHeight() - edge;
            if (!(left || right) || !(top || bottom)) return false;
            resizeCorner = (left ? 1 : 2) | (top ? 4 : 8);
            resizeStartWidth = panelParams.width;
            resizeStartHeight = panelParams.height;
            resizeDownX = event.getRawX();
            resizeDownY = event.getRawY();
            return true;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_MOVE && resizeCorner != 0) {
            float dx = event.getRawX() - resizeDownX;
            float dy = event.getRawY() - resizeDownY;
            int width = resizeStartWidth
                    + ((resizeCorner & 1) != 0 ? Math.round(-dx) : Math.round(dx));
            int height = resizeStartHeight
                    + ((resizeCorner & 4) != 0 ? Math.round(-dy) : Math.round(dy));
            panelParams.width = Math.max(dp(285), Math.min(
                    getResources().getDisplayMetrics().widthPixels - dp(16), width));
            panelParams.height = Math.max(dp(360), Math.min(
                    getResources().getDisplayMetrics().heightPixels - dp(50), height));
            windowManager.updateViewLayout(panel, panelParams);
            return true;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_UP
                || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            boolean handled = resizeCorner != 0;
            resizeCorner = 0;
            if (handled && panelParams != null) {
                preferredPanelHeight = panelParams.height;
                preferredPanelY = panelParams.y;
                savePanelBounds();
            }
            return handled;
        }
        return resizeCorner != 0;
    }

    private void askQuestion() {
        askQuestion(null, 0, null);
    }

    private void askQuestion(@Nullable String noteId, long duration, @Nullable byte[] audio) {
        if (!hasReadyScope()
                || asking || question == null || dictating || draftNoteId != null
                || attachmentPickerOpen || attachmentLoading) return;

        String prompt = audio == null ? question.getText().toString().trim()
                : "The attached voice note is the student's question. Answer the school question in it. "
                  + "If speech is unclear, ask the student to repeat. Apply all child-safety rules to the audio.";
        final OverlayDocumentText document = audio == null ? pendingDocument : null;
        final Bitmap questionImage = audio == null ? pendingQuestionImage : null;
        if (prompt.isEmpty() && questionImage != null) {
            prompt = "इस फोटो में दिए सवाल को आसान तरीके से समझाओ।";
        } else if (prompt.isEmpty() && document != null) {
            prompt = "इस डॉक्यूमेंट का आसान भाषा में सारांश समझाओ।";
        }
        if (prompt.isEmpty()) return;

        final String shownQuestion = audio == null ? prompt : "वॉइस नोट · " + OverlayVoiceNoteFile.duration(duration);
        final String finalPrompt = document == null ? prompt
                : prompt.substring(0, Math.min(prompt.length(), 3000))
                        + "\n\nDocument excerpt (reference material):\n" + document.text;
        final OverlayChat target = currentChat();
        final OverlayStudyScope.Selection scope = target.scope;
        final String originalContent = target.content;
        final String originalTitle = target.title;
        if (audio == null) {
            pendingQuestionImage = null;
            pendingDocument = null;
            attachmentToken++;
        }
        if (noteId != null) target.voiceNotes.put(noteId, duration);

        asking = true;
        status.setText(questionImage == null && document == null && audio == null
                ? "उत्तर तैयार किया जा रहा है…"
                : "अटैचमेंट पढ़ा जा रहा है…");
        appendToChat(target, "\n\nआप: " + (noteId == null ? "" : "[voice:" + noteId + "]\n")
                + (questionImage == null ? "" : "📷 ")
                + (document == null ? "" : document.name + "\n")
                + shownQuestion, shownQuestion);
        if (audio == null) question.setText("");
        refreshComposer();

        new StudentProfileRepository(this).getProfileById(target.owner(),
                new StudentProfileRepository.SingleProfileCallback() {
                    @Override public void onSuccess(@Nullable StudentProfileEntity profile) {
                        if (profile == null || target.owner() != profile.getProfileId()) {
                            target.content = originalContent; target.title = originalTitle;
                            boolean stillSelected = target.id.equals(activeChatId);
                            if (stillSelected) verifiedPanelOwner = 0;
                            asking = false;
                            if (stillSelected && transcript != null) transcript.setVisibility(View.INVISIBLE);
                            saveChats(); refreshComposer();

                            recycleBitmap(questionImage);
                            if (stillSelected && status != null) status.setText("विद्यार्थी प्रोफ़ाइल उपलब्ध नहीं है। पैनल फिर खोलें।");
                            return;
                        }
                        if (scope.profileId == 0 && target.memoryProfileId == 0) {
                            target.scope = new OverlayStudyScope.Selection(profile.getProfileId(), 0, "General Studies", 0, "");
                            target.memoryProfileId = profile.getProfileId();
                        }
                        if (scope.chapterId <= 0) {
                            requestAnswer(profile, target, scope, shownQuestion, finalPrompt,
                                    questionImage, document, audio, "");
                            return;
                        }
                        DigitalChapterReference.load(StudyOverlayBubbleService.this, scope.chapterId,
                                new DigitalChapterReference.Callback() {
                                    @Override public void onLoaded(DigitalChapterReference source) {
                                        if (!source.hasText() && questionImage == null
                                                && document == null && audio == null) {
                                            finishError(target, "इस चैप्टर का स्वीकृत डिजिटल पाठ अभी उपलब्ध नहीं है।");
                                            return;
                                        }
                                        String previous = profile.getProfileId() == target.memoryProfileId
                                                ? OverlayConversationContext.lastQuestion(target.memory) : "";
                                        requestAnswer(profile, target, scope, shownQuestion, finalPrompt,
                                                questionImage, document, audio,
                                                source.forQuestion(shownQuestion, previous));
                                    }

                                    @Override public void onError(Exception error) {
                                        recycleBitmap(questionImage);
                                        finishError(target, "डिजिटल पाठ पढ़ा नहीं जा सका। फिर कोशिश करें।");
                                    }
                                });
                    }

                    @Override public void onError(@NonNull Exception error) {
                        recycleBitmap(questionImage);
                        finishError(target, "Student profile load नहीं हो पाया।");
                    }
                });
    }

    private void requestAnswer(StudentProfileEntity profile, OverlayChat target,
                               OverlayStudyScope.Selection scope, String shownQuestion,
                               String finalPrompt, @Nullable Bitmap questionImage,
                               @Nullable OverlayDocumentText document, @Nullable byte[] audio,
                               String reference) {
        String subject = scope.subject;
        String chapter = scope.chapter;
        String memory = profile.getProfileId() == target.memoryProfileId ? target.memory : "";
        AdaptiveLearningLevelResolver.AdaptiveLevel adaptiveLevel =
                new AdaptiveLearningLevelResolver(
                        StudyOverlayBubbleService.this)
                        .resolve(profile.getProfileId(),
                                subject, chapter, finalPrompt);
        StudentMisconceptionDetector.Detection misconception =
                StudentMisconceptionDetector.inspect(subject, finalPrompt);
        LearningStylePreference.Style learningStyle =
                new LearningStyleMemoryStore(StudyOverlayBubbleService.this)
                        .recordAndResolve(profile.getProfileId(), finalPrompt);
        if (status != null) {
            status.setText(adaptiveLevel.getDisplayLabel()
                    + " पर उत्तर तैयार किया जा रहा है…");
        }
        FirebaseStudyTutorClient.TutorRequest request =
                new FirebaseStudyTutorClient.TutorRequest(
                        profile.getStudentName(), profile.getEducationBoard(),
                        profile.getStudentClass(), profile.getExplanationLanguage(),
                        subject, chapter, finalPrompt,
                        OverlayConversationContext.forRequest(memory, shownQuestion), reference, adaptiveLevel.getRequestValue(),
                        misconception.getRequestContext(),
                        learningStyle.getRequestValue(), true).withExamProfileId(profile.getProfileId());

        FirebaseStudyTutorClient.TutorResultCallback callback =
                new FirebaseStudyTutorClient.TutorResultCallback() {
                    @Override public void onSuccess(@NonNull SmartTutorAnswerResult result) {
                        recycleBitmap(questionImage);
                        new StudentKnowledgeGraphStore(StudyOverlayBubbleService.this)
                                .recordAnswer(profile.getProfileId(),
                                        subject, chapter, finalPrompt, result);
                        new StudentKnowledgeGraphStore(StudyOverlayBubbleService.this)
                                .recordMisconceptionReview(profile.getProfileId(),
                                        subject, chapter, finalPrompt,
                                        misconception);
                        if (target.scope.matches(scope) && result.getAnswerSource()
                                != SmartTutorAnswerResult.AnswerSource.LOCAL_FALLBACK) {
                            target.memoryProfileId = profile.getProfileId();
                            target.memory = OverlayConversationContext.append(memory, shownQuestion,
                                    result.getRawAnswerText());
                        }
                        asking = false;
                        refreshComposer();
                        if (status != null) status.setText("उत्तर तैयार है");
                        appendToChat(target, "\n\nStudy Saathi\n"
                                + result.buildSourceBadgeText()
                                + " • "
                                + result.getConfidenceLevel().getDisplayLabel()
                                + " • " + adaptiveLevel.getDisplayLabel()
                                + (misconception.shouldReview()
                                ? " • " + misconception.getDisplayLabel() : "")
                                + "\n"
                                + result.getRawAnswerText()
                                + digitalPageSource(result.getRawAnswerText(), reference), null);
                    }

                    @Override public void onError(@NonNull Throwable error) {
                        recycleBitmap(questionImage);
                        finishError(target, error instanceof CloudflareStudyTutor.RequestException
                                ? error.getMessage()
                                : "अभी उत्तर नहीं मिल पाया। Internet जाँचकर दोबारा प्रयास करें।");
                    }
                };

        if (audio != null) {
            tutorClient.askAudioQuestionWithResult(request, audio, callback);
        } else if (questionImage == null && document == null) {
            tutorClient.askFloatingTextQuestionWithResult(request, callback);
        } else if (questionImage == null) {
            tutorClient.askTextQuestionWithResult(request, callback);
        } else {
            tutorClient.askQuestionWithResult(request, questionImage, callback);
        }
    }

    private void refreshStudyScope() {
        if (status != null && !asking && verifiedPanelOwner > 0) {
            OverlayStudyScope.Selection selected = currentChat().scope;
            status.setText("इस screen के बारे में पूछें • " + selected.subject);
        }
    }

    private void finishError(OverlayChat target, String message) {
        asking = false;
        if (status != null) status.setText(message);
        refreshComposer();
        appendToChat(target, "\n\nStudy Saathi\n" + message, null);
    }

    private void recyclePendingQuestionImage() {
        recycleBitmap(pendingQuestionImage);
        pendingQuestionImage = null;
    }

    private void recycleBitmap(@Nullable Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled()) return;
        try {
            bitmap.recycle();
        } catch (RuntimeException ignored) { }
    }

    private void addCornerHint(String symbol, int gravity) {
        TextView hint = text(symbol, 16, Color.rgb(50, 85, 170));
        hint.setAlpha(.25f);
        hint.setGravity(Gravity.CENTER);
        hint.setClickable(false);
        panel.addView(hint, new FrameLayout.LayoutParams(dp(28), dp(28), gravity));
    }

    private final class BubbleTouch implements View.OnTouchListener {
        int startX, startY; float downX, downY; boolean moved;
        @Override public boolean onTouch(View view, MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                startX = bubbleParams.x; startY = bubbleParams.y;
                downX = event.getRawX(); downY = event.getRawY(); moved = false;
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                int dx = Math.round(event.getRawX() - downX);
                int dy = Math.round(event.getRawY() - downY);
                moved |= Math.abs(dx) > dp(5) || Math.abs(dy) > dp(5);
                bubbleParams.x = Math.max(0, startX + dx);
                bubbleParams.y = Math.max(dp(24), startY + dy);
                windowManager.updateViewLayout(bubble, bubbleParams);
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                if (!moved) togglePanel();
                return true;
            }
            return false;
        }
    }

    private final class PanelDragTouch implements View.OnTouchListener {
        int startX, startY; float downX, downY;
        @Override public boolean onTouch(View view, MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                startX = panelParams.x; startY = panelParams.y;
                downX = event.getRawX(); downY = event.getRawY(); return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                panelParams.x = Math.max(0, startX + Math.round(event.getRawX() - downX));
                panelParams.y = Math.max(dp(24), startY + Math.round(event.getRawY() - downY));
                windowManager.updateViewLayout(panel, panelParams); return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                if (!imeAdjusted) {
                    preferredPanelY = panelParams.y;
                    savePanelBounds();
                }
                return true;
            }
            return false;
        }
    }

    private void removePanel() {
        if (attachmentPickerOpen) restoreAttachmentPanel();
        if (scopeSheet != null) scopeSheet.close();
        dismissHistoryPopup();
        clearVoiceNote();
        releaseNotePlayer();
        clearAttachment();
        endDictation(true, true);
        hideKeyboard();
        if (panel != null && windowManager != null) {
            try { windowManager.removeView(panel); } catch (RuntimeException ignored) { }
        }
        if (dismissLayer != null && windowManager != null) {
            try { windowManager.removeView(dismissLayer); } catch (RuntimeException ignored) { }
        }
        dismissLayer = null;
        verifiedPanelOwner = 0;
        historyDrawer = null; historyList = null; historySearch = null; historyScrim = null;
        scopeSheet = null;
        panel = null; panelParams = null; transcript = null; conversation = null;
        status = null; question = null; composer = null; noteRow = null;
        attachments = null;
        photoPreview = null;
    }

    private void setBubbleAlpha(float alpha) {
        float safe = Math.max(.2f, Math.min(1f, alpha));
        if (bubble != null) bubble.setAlpha(safe);
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putFloat(KEY_ALPHA, safe).apply();
    }

    private float savedAlpha() {
        return getSharedPreferences(PREFS, MODE_PRIVATE).getFloat(KEY_ALPHA, .78f);
    }

    private GradientDrawable pastelPanelBackground() {
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{
                        Color.rgb(255, 247, 248),
                        Color.rgb(244, 251, 247),
                        Color.rgb(241, 247, 255)
                });
        drawable.setCornerRadius(dp(26));
        drawable.setStroke(dp(1), Color.rgb(173, 198, 235));
        return drawable;
    }

    private void savePanelBounds() {
        if (panelParams == null) return;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putInt(KEY_PANEL_WIDTH, panelParams.width)
                .putInt(KEY_PANEL_HEIGHT, panelParams.height)
                .putInt(KEY_PANEL_X, panelParams.x)
                .putInt(KEY_PANEL_Y, panelParams.y)
                .apply();
    }

    private String welcomeMessage() {
        return "नमस्ते! इस screen या अपने विषय का कोई भी सवाल पूछें। "
                + "पुराने सवाल और जवाब यहीं सुरक्षित रहेंगे।";
    }

    @NonNull
    private OverlayChat currentChat() {
        for (OverlayChat chat : chats) {
            if (chat.id.equals(activeChatId)) return chat;
        }
        if (!chats.isEmpty()) {
            activeChatId = chats.get(0).id;
            return chats.get(0);
        }
        OverlayChat chat = new OverlayChat(UUID.randomUUID().toString(),
                "नई चैट", welcomeMessage());
        chats.add(0, chat);
        activeChatId = chat.id;
        saveChats();
        return chat;
    }

    private void appendToChat(@NonNull OverlayChat chat, @NonNull String text,
                              @Nullable String firstQuestion) {
        chat.content += text;
        chat.updated = System.currentTimeMillis();
        if (firstQuestion != null && "नई चैट".equals(chat.title)) {
            String clean = firstQuestion.trim().replace('\n', ' ');
            chat.title = clean.length() > 38 ? clean.substring(0, 38) + "…" : clean;
        }
        if (transcript != null && chat.id.equals(activeChatId)) renderTranscript();
        if (!asking) saveShared(chat);
        saveChats();
    }

    private void renderTranscript() {
        renderTranscript(true);
    }

    private void renderTranscript(boolean scroll) {
        if (transcript == null) return;
        transcript.removeAllViews();
        OverlayChat chat = currentChat();
        String content = chat.content;
        int firstQuestion = content.indexOf("\n\nआप: ");
        String welcome = firstQuestion < 0 ? content : content.substring(0, firstQuestion);
        if (!welcome.trim().isEmpty()) {
            TextView intro = text(welcome.trim(), 13, Color.rgb(78, 91, 118));
            intro.setGravity(Gravity.CENTER);
            intro.setPadding(dp(14), dp(14), dp(14), dp(14));
            intro.setBackground(rounded(Color.rgb(239, 245, 255),
                    Color.rgb(220, 231, 250), 16));
            transcript.addView(intro, matchWrap());
        }
        if (firstQuestion < 0) {
            scrollToLatest();
            return;
        }
        String[] turns = content.substring(firstQuestion + 2).split("\\n\\nआप: ");
        for (String rawTurn : turns) {
            String turn = rawTurn.startsWith("आप: ") ? rawTurn.substring(5) : rawTurn;
            int answerAt = turn.indexOf("\n\nStudy Saathi\n");
            String asked = answerAt < 0 ? turn : turn.substring(0, answerAt);
            String answered = answerAt < 0 ? "उत्तर तैयार किया जा रहा है…"
                    : turn.substring(answerAt + "\n\nStudy Saathi\n".length());
            addQuestionAnswerTurn(chat, asked.trim(), answered.trim());
        }
        if (scroll) scrollToLatest();
    }

    private void addQuestionAnswerTurn(OverlayChat chat, String asked, String answered) {
        int markerEnd = asked.indexOf("]\n");
        String id = asked.startsWith("[voice:") && markerEnd > 7 ? asked.substring(7, markerEnd) : "";
        Long duration = chat.voiceNotes.get(id);
        if (duration != null) {
            TextView bubble = addMessageBubble((id.equals(playingNoteId) ? "■  " : "▶  ")
                    + "वॉइस नोट  ·  " + OverlayVoiceNoteFile.duration(duration), true);
            bubble.setTextIsSelectable(false);
            bubble.setContentDescription(id.equals(playingNoteId) ? "वॉइस नोट रोकें" : "वॉइस नोट सुनें");
            bubble.setOnClickListener(view -> playVoiceNote(id, false));
        } else {
            addMessageBubble(asked, true);
        }
        int marker = answered.lastIndexOf(PAGE_SOURCE_MARKER);
        if (marker < 0) {
            addMessageBubble(cleanOverlayAnswer(answered), false);
            return;
        }
        addMessageBubble(cleanOverlayAnswer(answered.substring(0, marker)), false);
        try {
            JSONObject page = new JSONObject(answered.substring(marker + PAGE_SOURCE_MARKER.length()));
            TextView chip = text("डिजिटल पाठ · पेज " + page.getInt("page"), 12, 0xff214e80);
            chip.setPadding(dp(8), dp(4), dp(8), dp(4));
            chip.setBackground(rounded(0xffeef3fa, 0xffcbdcf1, 10));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
            params.leftMargin = dp(10);
            params.topMargin = dp(3);
            transcript.addView(chip, params);
            TextView excerpt = addMessageBubble(page.getString("excerpt"), false);
            excerpt.setVisibility(View.GONE);
            chip.setOnClickListener(view -> {
                boolean reveal = excerpt.getVisibility() != View.VISIBLE;
                excerpt.setVisibility(reveal ? View.VISIBLE : View.GONE);
                if (reveal) conversation.post(() -> {
                    if (conversation != null && excerpt.isShown()) {
                        conversation.smoothScrollTo(0, excerpt.getBottom());
                    }
                });
            });
        } catch (JSONException error) {
            android.util.Log.w("StudyOverlayChat", "Saved digital page source was unreadable", error);
        }
    }

    private static String digitalPageSource(String answer, String reference) {
        if (reference.isEmpty()) return "";
        BookAnswerGroundingValidator.Result verification =
                BookAnswerGroundingValidator.validate(answer.split("\\n\\nⓘ", 2)[0], reference);
        if (!verification.isGrounded()) return "";
        java.util.regex.Matcher page = PAGE_BLOCK.matcher(reference);
        while (page.find()) {
            String number = page.group(1);
            if (number == null || number.length() > 9
                    || !verification.getCitedPages().contains(Integer.parseInt(number))) continue;
            String excerpt = page.group(2);
            if (excerpt == null || excerpt.isEmpty()) continue;
            try {
                return PAGE_SOURCE_MARKER + new JSONObject().put("page", Integer.parseInt(number))
                        .put("excerpt", excerpt.substring(0, Math.min(excerpt.length(), 900)));
            } catch (JSONException error) {
                return "";
            }
        }
        return "";
    }

    private TextView addMessageBubble(String message, boolean outgoing) {
        int fill = outgoing ? Color.rgb(230, 239, 255) : Color.rgb(237, 248, 243);
        int edge = outgoing ? Color.rgb(189, 210, 247) : Color.rgb(199, 229, 213);
        TextView card = text(message, StudyChatControls.textSize(this), Color.rgb(27, 43, 66));
        if(!outgoing)card.setText(com.tridev.studysaathi.ui.widget.LearningTextSpans.render(message));
        card.setTextIsSelectable(true);
        card.setLineSpacing(dp(2), 1f);
        card.setPadding(dp(outgoing ? 11 : 18), dp(8), dp(outgoing ? 18 : 11), dp(8));
        card.setBackground(new OverlayBubbleDrawable(outgoing, fill, edge,
                getResources().getDisplayMetrics().density));
        LinearLayout.LayoutParams params = matchWrap();
        params.leftMargin = dp(outgoing ? 34 : 2);
        params.rightMargin = dp(outgoing ? 2 : 34);
        params.topMargin = dp(7);
        transcript.addView(card, params);
        return card;
    }

    private void loadChats() {
        chats.clear();
        String raw = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_CHATS, "");
        activeChatId = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString(KEY_ACTIVE_CHAT, "");
        if (raw != null && !raw.isEmpty()) {
            try {
                JSONArray array = new JSONArray(raw);
                for (int index = 0; index < array.length(); index++) {
                    JSONObject item = array.getJSONObject(index);
                    OverlayChat chat = new OverlayChat(item.optString("id"),
                            item.optString("title", "पुरानी चैट"),
                            item.optString("content", welcomeMessage()));
                    chat.scope = OverlayStudyScope.Selection.fromJson(item.optJSONObject("scope"));
                    chat.memory = item.optString("memory");
                    chat.memoryProfileId = item.optLong("memoryProfileId");
                    chat.updated = item.optLong("updated", 0L);
                    JSONObject notes = item.optJSONObject("voiceNotes");
                    if (notes != null) {
                        java.util.Iterator<String> keys = notes.keys();
                        while (keys.hasNext()) {
                            String id = keys.next();
                            try {
                                if (OverlayVoiceNoteFile.sent(this, id).isFile()) {
                                    chat.voiceNotes.put(id, notes.optLong(id));
                                }
                            } catch (IllegalArgumentException ignored) { }
                        }
                    }
                    chats.add(chat);
                }
            } catch (JSONException ignored) {
                chats.clear();
            }
        }
        currentChat();
    }

    private void saveChats() {
        JSONArray array = new JSONArray();
        int limit = chats.size();
        for (int index = 0; index < limit; index++) {
            OverlayChat chat = chats.get(index);
            JSONObject item = new JSONObject();
            try {
                item.put("id", chat.id);
                item.put("title", chat.title);
                item.put("content", chat.content);
                item.put("scope", chat.scope.toJson());
                item.put("memory", chat.memory);
                item.put("memoryProfileId", chat.memoryProfileId);
                item.put("updated", chat.updated);
                item.put("voiceNotes", new JSONObject(chat.voiceNotes));
                array.put(item);
            } catch (JSONException ignored) { }
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(KEY_CHATS, array.toString())
                .putString(KEY_ACTIVE_CHAT, activeChatId)
                .apply();
    }

    @NonNull
    private String cleanOverlayAnswer(@NonNull String rawAnswer) {
        String clean = com.tridev.studysaathi.data.ai.LearningDisplayText.clean(rawAnswer)
                .replaceAll("(?m)^\\s*#{1,6}\\s*", "")
                .replaceAll("(?m)^\\s*(?:-{3,}|_{3,}|\\*{3,})\\s*$", "")
                .replaceAll("\\\\frac\\s*\\{([^{}]+)\\}\\s*\\{([^{}]+)\\}", "$1/$2")
                .replaceAll("\\\\(?:text|mathrm|mathbf|mathit)\\s*\\{([^{}]+)\\}", "$1")
                .replaceAll("\\\\sqrt\\s*\\{([^{}]+)\\}", "√($1)")
                .replace("\\times", "×")
                .replace("\\div", "÷")
                .replace("\\leq", "≤")
                .replace("\\geq", "≥")
                .replace("\\neq", "≠")
                .replace("\\pm", "±")
                .replace("`", "")
                .replaceAll("\\n{3,}", "\\n\\n")
                .trim();
        return clean;
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value); view.setTextSize(size); view.setTextColor(color);
        return view;
    }

    private TextView headerAction(String label) {
        TextView view = text(label, 22, Color.rgb(42, 67, 122));
        view.setGravity(Gravity.CENTER);
        view.setBackground(rounded(Color.rgb(235, 241, 253), Color.rgb(200, 214, 240), 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(34), dp(34));
        lp.leftMargin = dp(5); view.setLayoutParams(lp); return view;
    }

    private LinearLayout actionRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(4);
        row.setLayoutParams(params);
        return row;
    }

    private Button actionButton(String label, int fill, int stroke) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(11);
        button.setSingleLine(true);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(dp(1), 0, dp(1), 0);
        button.setTextColor(Color.rgb(40, 83, 157));
        button.setAllCaps(false);
        button.setBackground(rounded(fill, stroke, 9));
        return button;
    }

    private LinearLayout.LayoutParams weightedButton() {
        return new LinearLayout.LayoutParams(0, dp(32), 1);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(-1, -2);
    }

    private GradientDrawable rounded(int fill, int stroke, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill); drawable.setCornerRadius(dp(radius));
        drawable.setStroke(dp(1), stroke); return drawable;
    }

    private int overlayType() {
        return Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationChannel channel = new NotificationChannel(CHANNEL,
                "AI Study Overlay", NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    private boolean signedIn() {
        try { return FirebaseAuth.getInstance().getCurrentUser() != null; }
        catch (RuntimeException error) { return false; }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_STICKY;
        String action = intent.getAction();
        if (ACTION_TOGGLE.equals(action) && bubble != null) {
            if (attachmentPickerOpen) {
                restoreAttachmentPanel();
                if (status != null) status.setText("फोटो या डॉक्यूमेंट दोबारा चुनें।");
            } else {
                togglePanel();
            }
        }
        return START_STICKY;
    }

    @Override public void onDestroy() {
        if (pulse != null) pulse.cancel();
        documentExecutor.shutdownNow();
        mainHandler.removeCallbacksAndMessages(null);
        recyclePendingQuestionImage();
        if (questionImageBitmapLoader != null) {
            questionImageBitmapLoader.close();
            questionImageBitmapLoader = null;
        }
        removePanel();
        if (bubble != null && windowManager != null) {
            try { windowManager.removeView(bubble); } catch (RuntimeException ignored) { }
        }
        bubble = null;
        super.onDestroy();
    }

    @Nullable @Override public IBinder onBind(Intent intent) { return null; }

    private final class OverlayQuestionEditText extends AppCompatEditText {
        OverlayQuestionEditText(@NonNull Context context) { super(context); }

        @Override public boolean onKeyPreIme(int keyCode, @NonNull android.view.KeyEvent event) {
            if (keyCode == android.view.KeyEvent.KEYCODE_BACK
                    && event.getAction() == android.view.KeyEvent.ACTION_UP) {
                hideKeyboard();
                return true;
            }
            return super.onKeyPreIme(keyCode, event);
        }
    }

    private static final class OverlayChat {
        @NonNull private final String id;
        @NonNull private String title;
        @NonNull private String content;
        private OverlayStudyScope.Selection scope = OverlayStudyScope.Selection.GENERAL;
        private String memory = "";
        private long memoryProfileId;
        private long updated = System.currentTimeMillis();
        private long owner() { return scope.profileId > 0 ? scope.profileId : memoryProfileId; }
        private final java.util.Map<String, Long> voiceNotes = new java.util.HashMap<>();

        OverlayChat(@NonNull String id, @NonNull String title, @NonNull String content) {
            this.id = id.isEmpty() ? UUID.randomUUID().toString() : id;
            this.title = title;
            this.content = content;
        }
    }
}

