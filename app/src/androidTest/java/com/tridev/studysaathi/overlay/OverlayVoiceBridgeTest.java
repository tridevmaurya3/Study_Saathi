package com.tridev.studysaathi.overlay;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ResultReceiver;
import android.provider.Settings;

import androidx.core.os.BundleCompat;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

@RunWith(AndroidJUnit4.class)
public class OverlayVoiceBridgeTest {
    @Test public void stopReturnsFinalSpeech() throws Exception {
        verify(OverlayVoiceInputActivity.STOP, TestRecognitionService.TRANSCRIPT);
    }

    @Test public void cancelDiscardsPartialSpeech() throws Exception {
        verify(OverlayVoiceInputActivity.CANCEL, "");
    }

    private void verify(int command, String expected) throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String recognitionService = Settings.Secure.getString(context.getContentResolver(),
                "voice_recognition_service");
        assumeTrue(recognitionService != null
                && recognitionService.endsWith("/" + TestRecognitionService.class.getName()));
        assumeTrue(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED);

        CountDownLatch partial = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(1);
        AtomicReference<ResultReceiver> controller = new AtomicReference<>();
        AtomicReference<String> finalText = new AtomicReference<>();
        ResultReceiver events = new ResultReceiver(new Handler(Looper.getMainLooper())) {
            @Override protected void onReceiveResult(int event, Bundle data) {
                if (event == OverlayVoiceInputActivity.CONNECTED && data != null) {
                    controller.set(BundleCompat.getParcelable(data,
                            OverlayVoiceInputActivity.EXTRA_CONTROLS, ResultReceiver.class));
                } else if (event == OverlayVoiceInputActivity.PARTIAL) {
                    partial.countDown();
                } else if (event == OverlayVoiceInputActivity.COMPLETE
                        || event == OverlayVoiceInputActivity.FAILED) {
                    finalText.set(event == OverlayVoiceInputActivity.COMPLETE && data != null
                            ? data.getString(OverlayVoiceInputActivity.EXTRA_TEXT) : null);
                    finished.countDown();
                }
            }
        };
        Intent intent = new Intent(context, OverlayVoiceInputActivity.class)
                .putExtra(OverlayVoiceInputActivity.EXTRA_EVENTS, events);
        try (ActivityScenario<OverlayVoiceInputActivity> ignored = ActivityScenario.launch(intent)) {
            assertTrue("Speech recognizer did not supply a partial result",
                    partial.await(20, TimeUnit.SECONDS));
            assertNotNull(controller.get());
            controller.get().send(command, null);
            assertTrue(finished.await(10, TimeUnit.SECONDS));
            assertEquals(expected, finalText.get());
        }
    }
}
