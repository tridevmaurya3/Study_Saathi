package com.tridev.studysaathi.overlay;

import android.app.Activity;
import android.content.Intent;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ResultReceiver;
import android.view.View;

import androidx.core.os.BundleCompat;

import java.io.File;
import java.nio.file.Files;
import java.util.function.Consumer;

/** Gives the in-app composer the same record, review and send actions as the overlay. */
public final class CompanionVoiceNote {
    private final Activity activity;
    private final OverlayVoiceNoteView view;
    private final View composer;
    private final Consumer<byte[]> send;
    private final Consumer<String> error;
    private String id;
    private ResultReceiver controls;
    private MediaPlayer player;
    private boolean ready;
    private long duration;

    public CompanionVoiceNote(Activity activity, View composer, Consumer<byte[]> send, Consumer<String> error) {
        this.activity = activity;
        this.composer = composer;
        this.send = send;
        this.error = error;
        view = new OverlayVoiceNoteView(activity);
        view.setVisibility(View.GONE);
        view.remove.setOnClickListener(v -> clear());
        view.stop.setOnClickListener(v -> {
            if (controls != null) controls.send(OverlayVoiceNoteActivity.STOP, null);
        });
        view.play.setOnClickListener(v -> togglePlayback());
        view.send.setOnClickListener(v -> send());
    }

    public View view() { return view; }

    public void start() {
        if (id != null) return;
        String requestedId = OverlayVoiceNoteFile.newId();
        id = requestedId;
        view.setVisibility(View.VISIBLE);
        composer.setVisibility(View.GONE);
        view.render(false, false, false, 0);
        ResultReceiver events = new ResultReceiver(new Handler(Looper.getMainLooper())) {
            @Override protected void onReceiveResult(int code, Bundle data) {
                if (!requestedId.equals(id)) {
                    if (code == OverlayVoiceNoteActivity.CONNECTED && data != null) {
                        ResultReceiver commands = BundleCompat.getParcelable(data,
                                OverlayVoiceNoteActivity.EXTRA_CONTROLS, ResultReceiver.class);
                        if (commands != null) commands.send(OverlayVoiceNoteActivity.CANCEL, null);
                    }
                    OverlayVoiceNoteFile.draft(activity, requestedId).delete();
                    return;
                }
                switch (code) {
                    case OverlayVoiceNoteActivity.CONNECTED:
                        if (data != null) controls = BundleCompat.getParcelable(data,
                                OverlayVoiceNoteActivity.EXTRA_CONTROLS, ResultReceiver.class);
                        break;
                    case OverlayVoiceNoteActivity.STARTED:
                        view.render(false, true, false, 0);
                        break;
                    case OverlayVoiceNoteActivity.READY:
                        controls = null;
                        ready = true;
                        duration = data == null ? 0 : data.getLong(OverlayVoiceNoteActivity.EXTRA_DURATION);
                        view.render(true, false, false, duration);
                        break;
                    case OverlayVoiceNoteActivity.FAILED:
                        clear();
                        error.accept("वॉइस नोट रिकॉर्ड नहीं हुआ। माइक की अनुमति जाँचें।");
                        break;
                    default:
                        break;
                }
            }
        };
        try {
            activity.startActivity(new Intent(activity, OverlayVoiceNoteActivity.class)
                    .putExtra(OverlayVoiceNoteActivity.EXTRA_ID, requestedId)
                    .putExtra(OverlayVoiceNoteActivity.EXTRA_EVENTS, events));
        } catch (RuntimeException failure) {
            clear();
            error.accept("वॉइस रिकॉर्डिंग अभी उपलब्ध नहीं है।");
        }
    }

    public void clear() {
        String draft = id;
        id = null;
        if (controls != null) controls.send(OverlayVoiceNoteActivity.CANCEL, null);
        controls = null;
        releasePlayer();
        ready = false;
        duration = 0;
        if (draft != null) OverlayVoiceNoteFile.draft(activity, draft).delete();
        view.setVisibility(View.GONE);
        composer.setVisibility(View.VISIBLE);
    }

    private void togglePlayback() {
        if (!ready || id == null) return;
        if (player != null) {
            releasePlayer();
            view.render(true, false, false, duration);
            return;
        }
        try {
            MediaPlayer opened = new MediaPlayer();
            player = opened;
            opened.setDataSource(OverlayVoiceNoteFile.draft(activity, id).getAbsolutePath());
            opened.setOnPreparedListener(source -> {
                if (player != source) return;
                source.start();
                view.render(true, false, true, duration);
            });
            opened.setOnCompletionListener(source -> {
                if (player != source) return;
                releasePlayer();
                view.render(true, false, false, duration);
            });
            opened.setOnErrorListener((source, what, extra) -> {
                if (player == source) playbackFailed();
                return true;
            });
            opened.prepareAsync();
        } catch (Exception failure) {
            playbackFailed();
        }
    }

    private void playbackFailed() {
        releasePlayer();
        view.render(true, false, false, duration);
        error.accept("वॉइस नोट सुनाया नहीं जा सका।");
    }

    private void releasePlayer() {
        if (player == null) return;
        player.release();
        player = null;
    }

    private void send() {
        if (!ready || id == null) return;
        try {
            File draft = OverlayVoiceNoteFile.draft(activity, id);
            long size = draft.length();
            if (size <= 0 || size > 1_000_000) throw new java.io.IOException("Invalid voice note");
            byte[] audio = Files.readAllBytes(draft.toPath());
            clear();
            send.accept(audio);
        } catch (Exception failure) {
            error.accept("वॉइस नोट भेजने के लिए उपलब्ध नहीं है।");
        }
    }
}
