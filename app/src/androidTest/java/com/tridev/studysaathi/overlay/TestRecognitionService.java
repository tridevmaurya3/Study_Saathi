package com.tridev.studysaathi.overlay;

import android.content.Intent;
import android.os.Bundle;
import android.os.RemoteException;
import android.speech.RecognitionService;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;
import java.util.Collections;

/** Deterministic speech events for the overlay bridge test APK. */
public final class TestRecognitionService extends RecognitionService {
    static final String TRANSCRIPT = "ब्लैक होल समझाओ";

    @Override protected void onStartListening(Intent intent, Callback callback) {
        try {
            callback.readyForSpeech(new Bundle());
            callback.beginningOfSpeech();
            callback.rmsChanged(6f);
            callback.partialResults(speech());
        } catch (RemoteException ignored) {}
    }

    @Override protected void onStopListening(Callback callback) {
        try {
            callback.endOfSpeech();
            callback.results(speech());
        } catch (RemoteException ignored) {}
    }

    @Override protected void onCancel(Callback callback) {}

    private Bundle speech() {
        Bundle payload = new Bundle();
        payload.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION,
                new ArrayList<>(Collections.singletonList(TRANSCRIPT)));
        return payload;
    }
}
