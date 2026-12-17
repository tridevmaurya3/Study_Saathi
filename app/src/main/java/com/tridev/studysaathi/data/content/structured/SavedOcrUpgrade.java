package com.tridev.studysaathi.data.content.structured;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;
import android.util.Log;
import com.tridev.studysaathi.data.content.scanner.StructuredPageRecognizer;
import com.tridev.studysaathi.data.content.storage.DigitalChapterFiles;
import com.tridev.studysaathi.data.local.dao.SchoolBookChapterPageDao;
import com.tridev.studysaathi.data.local.database.StudySaathiDatabase;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterPageEntity;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;

/** Offline background upgrade of saved OCR; backups and conditional DB writes protect edits.
 * Versioned image re-read markers prevent repeating costly recognition on every app start.
 */
public final class SavedOcrUpgrade {
    private static final String VERSION = "smart_ocr_v2";
    private static final AtomicBoolean RUNNING = new AtomicBoolean();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private SavedOcrUpgrade() {}

    public static void start(Context context) {
        Context app=context.getApplicationContext();
        if(!RUNNING.compareAndSet(false,true)) return;
        WORKER.execute(() -> {
            try {
                SchoolBookChapterPageDao dao=StudySaathiDatabase.getInstance(app).schoolBookChapterPageDao();
                SharedPreferences state=app.getSharedPreferences("saved_ocr_upgrade",Context.MODE_PRIVATE);
                long after=0;
                while(!Thread.currentThread().isInterrupted()) {
                    List<SchoolBookChapterPageEntity> pages=dao.getOcrUpgradeBatch(after,16);
                    if(pages.isEmpty()) break;
                    for(SchoolBookChapterPageEntity page:pages) {
                        after=page.getChapterPageRowId();
                        try { upgradePage(app,dao,state,page); }
                        catch(InterruptedException stop) {Thread.currentThread().interrupt();return;}
                        catch(Exception error) {Log.w("SavedOcrUpgrade","Page OCR upgrade deferred",error);}
                    }
                }
            } catch(Exception error) {
                Log.w("SavedOcrUpgrade","Saved OCR upgrade deferred",error);
            } finally { RUNNING.set(false); }
        });
    }

    /** Cheap layout-only upgrade before any page is returned for review or study. */
    public static void upgradeStored(Context context, SchoolBookChapterPageDao dao, SchoolBookChapterPageEntity page) {
        if(page==null)return;
        try {
            String previous=page.getRawOcrText();
            String updated=StructuredOcr.upgradeStoredText(previous);
            persist(context,dao,page,previous,updated);
        } catch(Exception error) {
            Log.w("SavedOcrUpgrade","Stored OCR formatting deferred",error);
        }
    }

    private static void upgradePage(Context app, SchoolBookChapterPageDao dao, SharedPreferences state,
                                    SchoolBookChapterPageEntity page) throws Exception {
        upgradeStored(app,dao,page);
        if(page.getPersistentPageImagePath().isEmpty()) return;
        File image=DigitalChapterFiles.localScan(app,page.getPersistentPageImagePath());
        String key=VERSION+"_"+digest(page.getChapterPageId()+"|"+page.getChapterPageRowId()+"|"
                +image.getCanonicalPath()+"|"+image.length()+"|"+image.lastModified());
        if (state.getBoolean(key,false)) return;
        String previous=page.getRawOcrText();
        String fresh=StructuredPageRecognizer.recognizeFile(image.getAbsolutePath());
        if(fresh.trim().isEmpty())return;
        String updated=StructuredOcr.selectAutomaticReread(previous,fresh);
        if(persist(app,dao,page,previous,updated)) state.edit().putBoolean(key,true).apply();
    }

    private static synchronized boolean persist(Context app,SchoolBookChapterPageDao dao,
                              SchoolBookChapterPageEntity page,String previous,String updated) throws Exception {
        if(previous.equals(updated)||updated.trim().isEmpty())return true;
        File dir=new File(app.getFilesDir(),"saved_ocr_backups");
        if(!dir.isDirectory()&&!dir.mkdirs())return false;
        File backup=new File(dir,digest(page.getChapterPageId()+"|"+page.getChapterPageRowId()+"|"+previous)+".txt");
        if(!backup.isFile()) {
            AtomicFile atomic=new AtomicFile(backup);
            FileOutputStream stream=atomic.startWrite();
            try {stream.write(previous.getBytes(StandardCharsets.UTF_8));atomic.finishWrite(stream);}
            catch(Exception error){atomic.failWrite(stream);throw error;}
        }
        long now=System.currentTimeMillis();
        if(dao.upgradeOcrIfUnchanged(page.getChapterRowId(),page.getChapterPageRowId(),page.getPersistentPageImagePath(),
                previous,updated,now)!=1) return false;
        page.setRawOcrText(updated);page.setUpdatedAt(now);
        return true;
    }

    private static String digest(String value) throws Exception {
        byte[] bytes=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        StringBuilder out=new StringBuilder();for(byte b:bytes)out.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
        return out.toString();
    }
}
