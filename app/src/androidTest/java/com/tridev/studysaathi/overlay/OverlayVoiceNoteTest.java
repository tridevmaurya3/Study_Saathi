package com.tridev.studysaathi.overlay;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ResultReceiver;
import android.view.View;

import androidx.core.os.BundleCompat;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

@RunWith(AndroidJUnit4.class)
public class OverlayVoiceNoteTest {
    @Test public void recordingShowsStopAndDraftShowsPlayDeleteSend() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
            OverlayVoiceNoteView view = new OverlayVoiceNoteView(context);
            view.render(false, true, false, 2000);
            assertEquals(View.VISIBLE, view.stop.getVisibility());
            assertEquals(View.GONE, view.play.getVisibility());
            assertEquals(View.GONE, view.send.getVisibility());
            assertEquals(View.VISIBLE, view.remove.getVisibility());

            view.render(true, false, false, 2000);
            assertEquals(View.GONE, view.stop.getVisibility());
            assertEquals(View.VISIBLE, view.play.getVisibility());
            assertEquals(View.VISIBLE, view.remove.getVisibility());
            assertEquals(View.VISIBLE, view.send.getVisibility());
        });
    }

    @Test public void stopProducesPlayableAudioAndSendMovesItOutOfDrafts() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assumeTrue(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED);
        String id = OverlayVoiceNoteFile.newId();
        File draft = OverlayVoiceNoteFile.draft(context, id);
        File sent = OverlayVoiceNoteFile.sent(context, id);
        try {
            record(context, id, OverlayVoiceNoteActivity.STOP);
            assertTrue(draft.isFile());
            byte[] data = OverlayVoiceNoteFile.commit(context, id);
            assertTrue(data.length > 0);
            assertFalse(draft.exists());
            MediaExtractor extractor = new MediaExtractor();
            try {
                extractor.setDataSource(sent.getAbsolutePath());
                assertTrue(extractor.getTrackCount() > 0);
                assertTrue(extractor.getTrackFormat(0).getString(MediaFormat.KEY_MIME)
                        .startsWith("audio/"));
            } finally {
                extractor.release();
            }
            CountDownLatch played = new CountDownLatch(1);
            MediaPlayer player = new MediaPlayer();
            try {
                player.setDataSource(sent.getAbsolutePath());
                player.setOnCompletionListener(ignored -> played.countDown());
                player.prepare();
                assertTrue("Recorded note has no audio duration", player.getDuration() > 0);
                player.start();
                assertTrue("Recorded note did not play to completion", played.await(15, TimeUnit.SECONDS));
            } finally {
                player.release();
            }
        } finally {
            draft.delete();
            sent.delete();
        }
    }

    @Test public void cancelDiscardsUnsentRecording() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assumeTrue(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED);
        String id = OverlayVoiceNoteFile.newId();
        try {
            record(context, id, OverlayVoiceNoteActivity.CANCEL);
            assertFalse(OverlayVoiceNoteFile.draft(context, id).exists());
            assertFalse(OverlayVoiceNoteFile.sent(context, id).exists());
        } finally {
            OverlayVoiceNoteFile.draft(context, id).delete();
        }
    }

    private static void record(Context context, String id, int command) throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(1);
        AtomicReference<ResultReceiver> controls = new AtomicReference<>();
        AtomicReference<Integer> result = new AtomicReference<>();
        ResultReceiver events = new ResultReceiver(new Handler(Looper.getMainLooper())) {
            @Override protected void onReceiveResult(int event, Bundle data) {
                if (event == OverlayVoiceNoteActivity.CONNECTED && data != null) {
                    controls.set(BundleCompat.getParcelable(data,
                            OverlayVoiceNoteActivity.EXTRA_CONTROLS, ResultReceiver.class));
                } else if (event == OverlayVoiceNoteActivity.STARTED) {
                    started.countDown();
                } else if (event == OverlayVoiceNoteActivity.READY || event == OverlayVoiceNoteActivity.FAILED) {
                    result.set(event);
                    finished.countDown();
                }
            }
        };
        Intent intent = new Intent(context, OverlayVoiceNoteActivity.class)
                .putExtra(OverlayVoiceNoteActivity.EXTRA_ID, id)
                .putExtra(OverlayVoiceNoteActivity.EXTRA_EVENTS, events);

        try (ActivityScenario<OverlayVoiceNoteActivity> ignored = ActivityScenario.launch(intent)) {
            assertTrue("Recording did not start", started.await(25, TimeUnit.SECONDS));
            assertNotNull(controls.get());
            Thread.sleep(command == OverlayVoiceNoteActivity.STOP ? 3000 : 850);
            controls.get().send(command, null);
            assertTrue("Recording did not finish", finished.await(20, TimeUnit.SECONDS));
            assertEquals(command == OverlayVoiceNoteActivity.STOP
                    ? OverlayVoiceNoteActivity.READY : OverlayVoiceNoteActivity.FAILED,
                    result.get().intValue());
        }
    }
}
