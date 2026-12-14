package com.tridev.studysaathi.overlay;

import android.content.Context;
import android.os.SystemClock;

import java.io.File;
import java.io.FileInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.UUID;

final class OverlayVoiceNoteFile {
    static final int MAX_MS = 60_000;
    private static final int MAX_BYTES = 1_000_000;
    private static final long STALE_DRAFT_MS = 24L * 60 * 60 * 1000;

    static String newId() { return UUID.randomUUID().toString(); }

    static File draft(Context context, String id) {
        return file(new File(context.getCacheDir(), "overlay_voice_notes"), id);
    }

    static File sent(Context context, String id) {
        return file(new File(context.getFilesDir(), "overlay_voice_notes"), id);
    }

    private static File file(File directory, String id) {
        if (id == null || !id.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")) {
            throw new IllegalArgumentException("Invalid voice note ID.");
        }
        return new File(directory, id + ".m4a");
    }

    static void removeStaleDrafts(Context context) {
        File[] files = new File(context.getCacheDir(), "overlay_voice_notes").listFiles();
        if (files == null) return;
        long cutoff = System.currentTimeMillis() - STALE_DRAFT_MS;
        for (File file : files) {
            if (file.isFile() && file.getName().endsWith(".m4a") && file.lastModified() < cutoff) {
                file.delete();
            }
        }
    }

    static byte[] commit(Context context, String id) throws IOException {
        File draft = draft(context, id);
        if (!draft.isFile() || draft.length() == 0 || draft.length() > MAX_BYTES) {
            throw new IOException("Invalid recording.");
        }
        byte[] data;
        try (FileInputStream in = new FileInputStream(draft);
             ByteArrayOutputStream bytes = new ByteArrayOutputStream((int) draft.length())) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) {
                if (bytes.size() + count > MAX_BYTES) throw new IOException("Recording is too large.");
                bytes.write(buffer, 0, count);
            }
            data = bytes.toByteArray();
        }
        File sent = sent(context, id);
        File directory = sent.getParentFile();
        if ((!directory.isDirectory() && !directory.mkdirs()) || !draft.renameTo(sent)) {
            throw new IOException("Could not save voice note.");
        }
        return data;
    }

    static String duration(long milliseconds) {
        long seconds = Math.max(0, milliseconds) / 1000;
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    static long elapsed(long startedAt) {
        return Math.min(MAX_MS, SystemClock.elapsedRealtime() - startedAt);
    }

    private OverlayVoiceNoteFile() {}
}
