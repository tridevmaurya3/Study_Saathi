package com.tridev.studysaathi.overlay;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import com.tridev.studysaathi.data.ai.StudyVoiceLanguageHelper;

import java.util.ArrayList;

/** An owner-managed speech session. All calls and callbacks run on the main thread. */
public final class InlineDictation {
    public interface Listener {
        void level(float rms);
        void silence();
        void partial(String text);
        void complete(String text, boolean failed);
    }

    private final Context context;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private SpeechRecognizer recognizer;
    private String best = "";
    private final Runnable timeout = () -> finish(best, true);
    private boolean speaking;
    private boolean stopping;

    public InlineDictation(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void start(String language) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            throw new IllegalStateException("Speech recognition unavailable");
        }
        recognizer = SpeechRecognizer.createSpeechRecognizer(context);
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) {}
            @Override public void onBeginningOfSpeech() {
                if (recognizer == null || stopping) return;
                speaking = true;
                listener.level(5);
            }
            @Override public void onRmsChanged(float rmsdB) {
                if (recognizer != null && speaking && !stopping) listener.level(rmsdB);
            }
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEndOfSpeech() {
                speaking = false;
                if (recognizer != null) listener.silence();
            }
            @Override public void onError(int error) { finish(best, !stopping); }
            @Override public void onResults(Bundle results) {
                String text = firstResult(results);
                finish(text.isEmpty() ? best : text, false);
            }
            @Override public void onPartialResults(Bundle results) {
                if (recognizer == null) return;
                String text = firstResult(results);
                if (!text.isEmpty()) {
                    best = text;
                    listener.partial(text);
                }
            }
            @Override public void onEvent(int eventType, Bundle params) {}
        });
        Intent input = StudyVoiceLanguageHelper.createRecognitionIntent(language, "");
        input.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        recognizer.startListening(input);
        handler.postDelayed(timeout, 45_000);
    }

    public void stop() {
        if (recognizer == null || stopping) return;
        stopping = true;
        listener.silence();
        handler.removeCallbacks(timeout);
        try {
            recognizer.stopListening();
            handler.postDelayed(timeout, 2500);
        } catch (RuntimeException error) {
            finish(best, false);
        }
    }

    public void cancel() {
        handler.removeCallbacks(timeout);
        SpeechRecognizer active = recognizer;
        recognizer = null;
        if (active != null) active.destroy();
    }

    private void finish(String text, boolean error) {
        if (recognizer == null) return;
        cancel();
        listener.complete(text, error && text.isEmpty() && !stopping);
    }

    private static String firstResult(Bundle results) {
        ArrayList<String> values = results == null ? null
                : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return values == null || values.isEmpty() || values.get(0) == null ? "" : values.get(0).trim();
    }
}
