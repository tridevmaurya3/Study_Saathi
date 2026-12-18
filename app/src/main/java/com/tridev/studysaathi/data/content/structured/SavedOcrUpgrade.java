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
    private static final String VERSION = "smart_ocr_v4";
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
        if(com.tridev.studysaathi.data.content.scanner.GeminiOcrDraft.read(context,page)!=null)return;
        try {
            String previous=page.getRawOcrText();
            String updated=StructuredOcr.upgradeStoredText(previous);
            persist(context,dao,page,previous,updated,false);
        } catch(Exception error) {
            Log.w("SavedOcrUpgrade","Stored OCR formatting deferred",error);
        }
    }

    private static void upgradePage(Context app, SchoolBookChapterPageDao dao, SharedPreferences state,
                                    SchoolBookChapterPageEntity page) throws Exception {
        if(com.tridev.studysaathi.data.content.scanner.GeminiOcrDraft.read(app,page)!=null)return;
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
        if(persist(app,dao,page,previous,updated,true)) state.edit().putBoolean(key,true).apply();
    }

    private static synchronized boolean persist(Context app,SchoolBookChapterPageDao dao,
                              SchoolBookChapterPageEntity page,String previous,String updated,boolean reextract) throws Exception {
        if(updated.trim().isEmpty())return false;
        String[] old = sections(page);
        String[] fresh = old.clone();
        for(int i=0;i<old.length;i++)if(i!=8&&containsSource(previous,old[i]))fresh[i]=StructuredOcr.upgradeStoredText(old[i]);
        // Reuse the all-subject extraction path for old pages, but do not overwrite manually
        // authored sections or discard recognized content if a new extraction is incomplete.
        if(reextract||!previous.equals(updated)){
            int number=Math.max(1,page.getSourceDocumentPageNumber());
            com.tridev.studysaathi.data.content.scanner.BookPageOcrScanner.BookOcrResult result =
                    com.tridev.studysaathi.data.content.scanner.BookPageOcrScanner.fromSavedText(page.getPersistentPageImagePath(),updated,number);
            SchoolBookChapterPageEntity derived=com.tridev.studysaathi.mapper.BookOcrPageEntityMapper.toPageEntity(
                    result,result.getPages().get(0),1,page.getPageTitle().isEmpty()?"Page":page.getPageTitle(),Math.max(1,page.getPageOrder()),page.getPersistentPageImagePath());
            String[] candidate=sections(derived);
            for(int i=0;i<old.length;i++){
                if(i==8)continue;
                if(old[i].trim().isEmpty()&&containsSource(updated,candidate[i]))fresh[i]=candidate[i];
                else if(containsSource(previous,old[i])&&containsSource(candidate[i],fresh[i]))fresh[i]=candidate[i];
            }
            if(ownedExercises(old[8])&&containsSource(ExercisePresentation.display(candidate[8]),ExercisePresentation.display(old[8])))fresh[8]=candidate[8];
            else if((old[8].trim().isEmpty()||"[]".equals(old[8].trim()))&&ownedExercises(candidate[8])
                    &&updated.matches("(?is).*(?:अभ्यास[-– ]?कार्य|exercise|practice|worksheet).*"))fresh[8]=candidate[8];
        }
        fresh[8]=upgradeExercises(fresh[8]);
        if(previous.equals(updated)&&java.util.Arrays.equals(old,fresh))return true;
        File dir=new File(app.getFilesDir(),"saved_ocr_backups");
        if(!dir.isDirectory()&&!dir.mkdirs())return false;
        org.json.JSONObject payload=new org.json.JSONObject();
        payload.put("raw",previous);payload.put("sections",new org.json.JSONArray(java.util.Arrays.asList(old)));
        String backupText=payload.toString();
        File backup=new File(dir,digest(page.getChapterPageId()+"|"+page.getChapterPageRowId()+"|"+backupText)+".json");
        if(!backup.isFile()) {
            AtomicFile atomic=new AtomicFile(backup);
            FileOutputStream stream=atomic.startWrite();
            try {stream.write(backupText.getBytes(StandardCharsets.UTF_8));atomic.finishWrite(stream);}
            catch(Exception error){atomic.failWrite(stream);throw error;}
        }
        long now=System.currentTimeMillis();
        if(dao.upgradePageContentIfUnchanged(page.getChapterRowId(),page.getChapterPageRowId(),page.getPersistentPageImagePath(),previous,page.getUpdatedAt(),
                updated,fresh[0],fresh[1],fresh[2],fresh[3],fresh[4],fresh[5],fresh[6],fresh[7],fresh[8],fresh[9],fresh[10],now)!=1)return false;
        page.setRawOcrText(updated);page.setUpdatedAt(now);
        page.setIntroductionEnglish(fresh[0]);page.setIntroductionHindi(fresh[1]);page.setExplanationEnglish(fresh[2]);page.setExplanationHindi(fresh[3]);
        page.setKeyPointsEnglish(fresh[4]);page.setKeyPointsHindi(fresh[5]);page.setExamplesEnglish(fresh[6]);page.setExamplesHindi(fresh[7]);
        page.setExercisesJson(fresh[8]);page.setSummaryEnglish(fresh[9]);page.setSummaryHindi(fresh[10]);
        return true;
    }
    private static String[] sections(SchoolBookChapterPageEntity p){
        return new String[]{p.getIntroductionEnglish(),p.getIntroductionHindi(),p.getExplanationEnglish(),p.getExplanationHindi(),
                p.getKeyPointsEnglish(),p.getKeyPointsHindi(),p.getExamplesEnglish(),p.getExamplesHindi(),p.getExercisesJson(),
                p.getSummaryEnglish(),p.getSummaryHindi()};
    }
    private static boolean containsSource(String whole,String part){
        String full=whole.replaceAll("\\s+"," "), item=part.trim().replaceAll("\\s+"," ");
        return !item.isEmpty()&&full.contains(item);
    }
    private static boolean ownedExercises(String json){
        try{
            org.json.JSONArray a=new org.json.JSONArray(json);
            if(a.length()==0)return false;
            for(int i=0;i<a.length();i++)if(!"BOOK_PAGE_OCR".equals(a.getJSONObject(i).optString("source")))return false;
            return true;
        }catch(Exception e){return false;}
    }
    private static String upgradeExercises(String json){
        if(!ownedExercises(json))return json;
        try{
            org.json.JSONArray a=new org.json.JSONArray(json);
            for(int i=0;i<a.length();i++){
                org.json.JSONObject o=a.getJSONObject(i);
                for(String key:new String[]{"question","question_english","question_hindi"})if(o.has(key)&&o.opt(key) instanceof String)
                    o.put(key,StructuredOcr.upgradeStoredText(o.getString(key)));
            }
            return a.toString();
        }catch(Exception e){return json;}
    }

    private static String digest(String value) throws Exception {
        byte[] bytes=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        StringBuilder out=new StringBuilder();for(byte b:bytes)out.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
        return out.toString();
    }
}

