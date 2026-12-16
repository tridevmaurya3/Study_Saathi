package com.tridev.studysaathi.overlay;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ResultReceiver;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.IntentCompat;

import com.tridev.studysaathi.data.ai.StudyVoiceLanguageHelper;
import com.tridev.studysaathi.data.local.entity.StudentProfileEntity;
import com.tridev.studysaathi.data.repository.StudentProfileRepository;

import java.util.ArrayList;

/** Keeps microphone permission and recognition in a visible activity while the overlay owns the controls. */
public final class OverlayVoiceInputActivity extends ComponentActivity {
    static final String EXTRA_EVENTS = "overlay_voice_events";
    static final String EXTRA_PROFILE_ID = "overlay_voice_profile_id";
    static final String EXTRA_CONTROLS = "overlay_voice_controls";
    static final String EXTRA_TEXT = "overlay_voice_text";
    static final String EXTRA_LEVEL = "overlay_voice_level";
    static final int CONNECTED = 1, SPEAKING = 2, SILENT = 3, PARTIAL = 4, COMPLETE = 5, FAILED = 6;
    static final int CANCEL = 1, STOP = 2;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private ResultReceiver events;
    private SpeechRecognizer recognizer;
    private String bestText = "";
    private final Runnable stopTimeout = () -> finishVoice(COMPLETE, bestText);
    private boolean finished;
    private boolean stopping;

    private final ActivityResultLauncher<String> microphonePermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (finished) return;
                if (granted) loadLanguage();
                else finishVoice(FAILED, "");
            });

    @Override protected void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        events = IntentCompat.getParcelableExtra(getIntent(), EXTRA_EVENTS, ResultReceiver.class);
        if (events == null) {
            finish();
            return;
        }
        if (state != null) {
            finishVoice(FAILED, "");
            return;
        }
        Bundle connection = new Bundle();
        connection.putParcelable(EXTRA_CONTROLS, new ResultReceiver(handler) {
            @Override protected void onReceiveResult(int result, Bundle data) {
                if (finished) return;
                if (result == CANCEL) finishVoice(COMPLETE, "");
                else if (result == STOP) stopListening();
            }
        });
        events.send(CONNECTED, connection);
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            loadLanguage();
        } else {
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO);
        }
    }

    private void loadLanguage() {
        long selectedId = getIntent().getLongExtra(EXTRA_PROFILE_ID, 0);
        StudentProfileRepository repo = new StudentProfileRepository(this);
        StudentProfileRepository.SingleProfileCallback callback = new StudentProfileRepository.SingleProfileCallback() {
            @Override public void onSuccess(@Nullable StudentProfileEntity profile) {
                if (selectedId > 0 && (profile == null || profile.getProfileId() != selectedId)) {
                    finishVoice(FAILED, ""); return;
                }
                startListening(profile == null ? "" : profile.getExplanationLanguage());
            }
            @Override public void onError(@NonNull Exception error) {
                if (selectedId > 0) finishVoice(FAILED, ""); else startListening("");
            }
        };
        if (selectedId > 0) repo.getProfileById(selectedId, callback); else repo.getActiveProfile(callback);
    }

    private void startListening(String language) {
        if (finished || isFinishing() || isDestroyed()) return;
        try {
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                finishVoice(FAILED, "");
                return;
            }
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(new RecognitionListener() {
                private boolean speaking;

                @Override public void onReadyForSpeech(Bundle params) {}
                @Override public void onBeginningOfSpeech() {
                    speaking = true;
                    sendLevel(5f);
                }
                @Override public void onRmsChanged(float level) {
                    if (speaking && !stopping) sendLevel(level);
                }
                @Override public void onBufferReceived(byte[] buffer) {}
                @Override public void onEndOfSpeech() {
                    speaking = false;
                    events.send(SILENT, null);
                }
                @Override public void onError(int code) {
                    finishVoice(stopping || !bestText.isEmpty() ? COMPLETE : FAILED, bestText);
                }
                @Override public void onResults(Bundle results) {
                    String text = recognizedText(results);
                    finishVoice(COMPLETE, text.isEmpty() ? bestText : text);
                }
                @Override public void onPartialResults(Bundle results) {
                    String text = recognizedText(results);
                    if (!text.isEmpty() && !finished) {
                        bestText = text;
                        Bundle data = new Bundle();
                        data.putString(EXTRA_TEXT, text);
                        events.send(PARTIAL, data);
                    }
                }
                @Override public void onEvent(int type, Bundle params) {}
            });
            Intent intent = StudyVoiceLanguageHelper.createRecognitionIntent(language, "");
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            recognizer.startListening(intent);
        } catch (RuntimeException error) {
            finishVoice(FAILED, "");
        }
    }

    private void sendLevel(float level) {
        if (finished) return;
        Bundle data = new Bundle();
        data.putFloat(EXTRA_LEVEL, level);
        events.send(SPEAKING, data);
    }

    private static String recognizedText(@Nullable Bundle results) {
        ArrayList<String> options = results == null ? null
                : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return options == null || options.isEmpty() || options.get(0) == null
                ? "" : options.get(0).trim();
    }

    private void stopListening() {
        if (stopping) return;
        stopping = true;
        events.send(SILENT, null);
        if (recognizer == null) {
            finishVoice(COMPLETE, bestText);
            return;
        }
        try {
            recognizer.stopListening();
            handler.postDelayed(stopTimeout, 2500);
        } catch (RuntimeException error) {
            finishVoice(COMPLETE, bestText);
        }
    }

    private void finishVoice(int result, String text) {
        if (finished) return;
        finished = true;
        if (events != null) {
            Bundle data = new Bundle();
            data.putString(EXTRA_TEXT, text);
            events.send(result, data);
        }
        finish();
    }

    @Override protected void onStop() {
        if (recognizer != null && !finished) finishVoice(COMPLETE, bestText);
        super.onStop();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (!finished && events != null) events.send(FAILED, null);
        finished = true;
        if (recognizer != null) {
            recognizer.cancel();
            recognizer.destroy();
            recognizer = null;
        }
        super.onDestroy();
    }
}
