package com.tridev.studysaathi.data.content.scanner;

import android.content.Context;
import android.util.AtomicFile;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterPageEntity;
import com.tridev.studysaathi.data.content.storage.DigitalChapterFiles;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Local, per-page reversible OCR draft. Original scans are never modified. */
public final class GeminiOcrDraft {
    public final String before;
    public final String proposed;
    private GeminiOcrDraft(String before, String proposed) {
        this.before = before; this.proposed = proposed;
    }
    private static AtomicFile file(Context context, SchoolBookChapterPageEntity page) {
        File dir = new File(context.getNoBackupFilesDir(), "gemini_chapter_ocr");
        return new AtomicFile(new File(dir, page.getChapterRowId() + "_" + page.getChapterPageRowId() + ".json"));
    }
    public static String signature(Context context, SchoolBookChapterPageEntity page) throws IOException {
        File source = DigitalChapterFiles.localScan(context, page.getPersistentPageImagePath());
        return page.getChapterPageId() + "|" + source.getCanonicalPath() + "|" + source.length() + "|" + source.lastModified();
    }
    public static GeminiOcrDraft read(Context context, SchoolBookChapterPageEntity page) {
        try {
            AtomicFile atomic = file(context, page);
            if (!atomic.getBaseFile().isFile()) return null;
            JSONObject json = new JSONObject(new String(atomic.readFully(), StandardCharsets.UTF_8));
            if (!signature(context, page).equals(json.getString("source"))) return null;
            String before = json.getString("before"), proposed = json.getString("proposed");
            String raw = page.getRawOcrText();
            if (!raw.equals(before) && !raw.equals(proposed)) return null;
            return new GeminiOcrDraft(before, proposed);
        } catch (Exception invalid) { return null; }
    }
    public static void save(Context context, SchoolBookChapterPageEntity page, String signature,
                            String raw, String proposed) throws Exception {
        if (!signature.equals(signature(context, page))) throw new IOException("Scan changed during recognition.");
        AtomicFile atomic = file(context, page);
        File dir = atomic.getBaseFile().getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Cannot save OCR draft.");
        JSONObject json = new JSONObject();
        json.put("source", signature); json.put("before", raw); json.put("proposed", proposed);
        FileOutputStream stream = atomic.startWrite();
        try {
            stream.write(json.toString().getBytes(StandardCharsets.UTF_8));
            atomic.finishWrite(stream);
        } catch (Exception failure) {
            atomic.failWrite(stream); throw failure;
        }
    }
}
