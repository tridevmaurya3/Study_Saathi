package com.tridev.studysaathi.overlay;

import android.Manifest;
import android.content.pm.PackageManager;
import android.media.MediaMetadataRetriever;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ResultReceiver;
import android.os.SystemClock;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.IntentCompat;

import java.io.File;
import java.io.IOException;

/** Visible microphone-permission host. The overlay owns the recording and review controls. */
public final class OverlayVoiceNoteActivity extends ComponentActivity {
    static final String EXTRA_EVENTS = "recording_events";
    static final String EXTRA_CONTROLS = "recording_controls";
    static final String EXTRA_ID = "recording_id";
    static final String EXTRA_DURATION = "recording_duration";
    static final int CONNECTED = 1, STARTED = 2, READY = 3, FAILED = 4;
    static final int CANCEL = 1, STOP = 2;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private ResultReceiver events;
    private MediaRecorder recorder;
    private File output;
    private long startedAt;
    private boolean finished;
    private boolean recording;
    private boolean microphoneGranted;
    private boolean resumed;
    private final Runnable limitRecording = () -> finishRecording(true);
    private final ActivityResultLauncher<String> permission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                microphoneGranted = granted;
                if (granted && resumed) startRecording();
                else if (!granted) finishRecording(false);
            });

    @Override protected void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        events = IntentCompat.getParcelableExtra(getIntent(), EXTRA_EVENTS, ResultReceiver.class);
        if (events == null || state != null) {
            finishRecording(false);
            return;
        }
        try {
            output = OverlayVoiceNoteFile.draft(this, getIntent().getStringExtra(EXTRA_ID));
        } catch (IllegalArgumentException error) {
            finishRecording(false);
            return;
        }
        Bundle data = new Bundle();
        data.putParcelable(EXTRA_CONTROLS, new ResultReceiver(handler) {
            @Override protected void onReceiveResult(int command, Bundle data) {
                if (command == CANCEL) finishRecording(false);
                if (command == STOP) finishRecording(true);
            }
        });
        events.send(CONNECTED, data);
        microphoneGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
        if (!microphoneGranted) permission.launch(Manifest.permission.RECORD_AUDIO);
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        if (microphoneGranted) startRecording();
    }

    @Override protected void onPause() {
        resumed = false;
        super.onPause();
    }

    @SuppressWarnings("deprecation")
    private void startRecording() {
        if (finished || recorder != null || isFinishing()) return;
        try {
            File directory = output.getParentFile();
            if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("No draft folder.");
            recorder = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(this) : new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioSamplingRate(24_000);
            recorder.setAudioEncodingBitRate(64_000);
            recorder.setAudioChannels(1);
            recorder.setOutputFile(output.getAbsolutePath());
            recorder.setOnErrorListener((source, what, extra) -> finishRecording(false));
            recorder.prepare();
            recorder.start();
            startedAt = SystemClock.elapsedRealtime();
            recording = true;
            handler.postDelayed(limitRecording, OverlayVoiceNoteFile.MAX_MS);
            events.send(STARTED, null);
        } catch (IOException | RuntimeException error) {
            finishRecording(false);
        }
    }

    private void finishRecording(boolean keep) {
        if (finished) return;
        finished = true;
        handler.removeCallbacks(limitRecording);
        long duration = recording ? OverlayVoiceNoteFile.elapsed(startedAt) : 0;
        boolean valid = keep && recording && duration >= 300;
        if (recorder != null) {
            try {
                if (recording) recorder.stop();
            } catch (RuntimeException error) {
                valid = false;
            } finally {
                recorder.release();
                recorder = null;
            }
        }
        long savedDuration = valid && output != null ? recordedDuration(output) : 0;
        boolean handedOff = savedDuration > 0;
        if (!handedOff && output != null) output.delete();
        if (events != null) {
            Bundle data = new Bundle();
            data.putLong(EXTRA_DURATION, savedDuration);
            events.send(handedOff ? READY : FAILED, data);
        }
        if (!isFinishing()) finish();
    }

    private static long recordedDuration(File file) {
        if (file.length() == 0) return 0;
        try {
            MediaMetadataRetriever metadata = new MediaMetadataRetriever();
            try {
                metadata.setDataSource(file.getAbsolutePath());
                return Long.parseLong(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            } finally {
                metadata.release();
            }
        } catch (IOException | RuntimeException failure) {
            return 0;
        }
    }

    @Override protected void onStop() {
        if (recording && !finished) finishRecording(false);
        super.onStop();
    }

    @Override protected void onDestroy() {
        if (!finished) finishRecording(false);
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
