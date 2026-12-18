package com.tridev.studysaathi.backup;

import android.content.Context;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class BackupArchiveTest {
    private JSONObject table(String name, JSONObject row) throws Exception {
        return new JSONObject().put("table_name",name).put("rows",new JSONArray().put(row));
    }
    private JSONObject data(File scan) throws Exception {
        JSONArray tables=new JSONArray()
            .put(table("student_profiles",new JSONObject().put("profile_id",1).put("created_at",100).put("student_name","Student")))
            .put(table("school_curriculum_profiles",new JSONObject().put("profile_id",1)))
            .put(table("school_subjects",new JSONObject().put("subject_row_id",2).put("profile_id",1).put("subject_id","Sanskrit")))
            .put(table("school_books",new JSONObject().put("book_row_id",3).put("subject_row_id",2).put("book_id","Book")))
            .put(table("school_book_chapters",new JSONObject().put("chapter_row_id",4).put("book_row_id",3).put("chapter_id","Chapter")))
            .put(table("school_book_chapter_pages",new JSONObject().put("chapter_page_row_id",5).put("chapter_row_id",4)
                .put("chapter_page_id","Page-unique").put("persistent_page_image_path",scan.getAbsolutePath()).put("raw_ocr_text","संस्कृत")));
        return new JSONObject().put("database",new JSONObject().put("tables",tables));
    }
    @Test public void archiveIncludesOriginalAndRetainsDigitalText()throws Exception {
        Context c=ApplicationProvider.getApplicationContext();
        File scan=File.createTempFile("backup-test-",".jpg",c.getFilesDir());
        try {
            try(FileOutputStream out=new FileOutputStream(scan)){out.write("original-test".getBytes(StandardCharsets.UTF_8));}
            JSONObject data=data(scan); ByteArrayOutputStream out=new ByteArrayOutputStream();
            BackupArchive.write(c,data,out);
            try(BackupArchive.Loaded result=BackupArchive.read(c,new ByteArrayInputStream(out.toByteArray()))){
                assertEquals(1,result.assets());
                JSONObject page=BackupArchive.tables(result.data).get("school_book_chapter_pages").getJSONObject(0);
                assertEquals("संस्कृत",page.getString("raw_ocr_text"));
                assertEquals("",page.getString("persistent_page_image_path"));
                assertTrue(scan.isFile());
            }
        }finally{scan.delete();}
    }
    @Test public void cloudIncludesOnlyDerivedDiagramNotOriginal()throws Exception{
        Context c=ApplicationProvider.getApplicationContext();
        File scan=File.createTempFile("backup-test-",".jpg",c.getFilesDir()), figure=new File(scan+".diagram.jpg");
        try{
            try(FileOutputStream f=new FileOutputStream(figure)){f.write(new byte[]{1,2,3});}
            JSONObject data=data(scan);
            BackupArchive.addDigitalDiagrams(c,data);BackupArchive.sanitizePaths(data);
            assertEquals(1,data.getJSONArray("digital_diagrams").length());
            assertFalse(data.toString().contains(scan.getAbsolutePath()));
            assertFalse(data.has("scan_assets"));
        }finally{scan.delete();figure.delete();}
    }
    @Test public void pathTraversalRejected()throws Exception{
        Context c=ApplicationProvider.getApplicationContext();ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(ZipOutputStream zip=new ZipOutputStream(out)){
            zip.putNextEntry(new ZipEntry("backup.json"));
            zip.write("{\"scan_assets\":[]}".getBytes(StandardCharsets.UTF_8));zip.closeEntry();
            zip.putNextEntry(new ZipEntry("../escape"));zip.write(1);zip.closeEntry();
        }
        try(BackupArchive.Loaded ignored=BackupArchive.read(c,new ByteArrayInputStream(out.toByteArray()))){fail("Unexpected archive accepted");}
        catch(IOException expected){}
    }
    @Test public void missingScansRecoverWithoutChangingDigitalContent()throws Exception{
        Context c=ApplicationProvider.getApplicationContext();
        File scan=File.createTempFile("backup-test-",".jpg",c.getFilesDir());
        File[] recoveredPath={null};
        try{
            try(FileOutputStream f=new FileOutputStream(scan)){f.write(new byte[]{6,7,8});}
            JSONObject original=data(scan);
            ByteArrayOutputStream out=new ByteArrayOutputStream();BackupArchive.write(c,original,out);
            JSONObject current=data(scan);
            JSONObject page=BackupArchive.tables(current).get("school_book_chapter_pages").getJSONObject(0);
            page.put("persistent_page_image_path","").put("raw_ocr_text","नया डिजिटल पाठ");
            androidx.sqlite.db.SupportSQLiteDatabase db=(androidx.sqlite.db.SupportSQLiteDatabase)
                java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class[]{androidx.sqlite.db.SupportSQLiteDatabase.class},(proxy,method,args)->{
                        if(method.getName().equals("update")){
                            android.content.ContentValues v=(android.content.ContentValues)args[2];
                            assertEquals(1,v.size());recoveredPath[0]=new File(v.getAsString("persistent_page_image_path"));return 1;
                        }
                        return null;
                    });
            try(BackupArchive.Loaded loaded=BackupArchive.read(c,new ByteArrayInputStream(out.toByteArray()))){
                assertEquals(1,BackupArchive.recover(c,db,loaded,current));
                assertEquals("नया डिजिटल पाठ",page.getString("raw_ocr_text"));
                assertTrue(recoveredPath[0].isFile());assertEquals(3L,recoveredPath[0].length());
                assertEquals(0,BackupArchive.recover(c,db,loaded,current));
            }
        }finally{scan.delete();if(recoveredPath[0]!=null)recoveredPath[0].delete();}
    }
    @Test public void corruptedOriginalIsRejectedBeforeRestore()throws Exception{
        Context c=ApplicationProvider.getApplicationContext();File scan=File.createTempFile("backup-test-",".jpg",c.getFilesDir());
        try{
            try(FileOutputStream f=new FileOutputStream(scan)){f.write(9);}
            ByteArrayOutputStream valid=new ByteArrayOutputStream();BackupArchive.write(c,data(scan),valid);
            ByteArrayOutputStream corrupted=new ByteArrayOutputStream();
            try(ZipInputStream in=new ZipInputStream(new ByteArrayInputStream(valid.toByteArray()));ZipOutputStream out=new ZipOutputStream(corrupted)){
                ZipEntry e;while((e=in.getNextEntry())!=null){out.putNextEntry(new ZipEntry(e.getName()));
                    if(e.getName().startsWith("files/"))out.write(0);else{byte[] b=new byte[1024];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
                    out.closeEntry();in.closeEntry();
                }
            }
            try(BackupArchive.Loaded ignored=BackupArchive.read(c,new ByteArrayInputStream(corrupted.toByteArray()))){fail("Corrupt asset accepted");}
            catch(IOException expected){}
        }finally{scan.delete();}
    }
    @Test public void rotationVerificationRejectsTruncatedArchive()throws Exception{
        Context c=ApplicationProvider.getApplicationContext();
        File scan=File.createTempFile("rotation-scan-",".jpg",c.getFilesDir());
        File good=File.createTempFile("rotation-good-",".zip",c.getCacheDir());
        File truncated=File.createTempFile("rotation-bad-",".zip",c.getCacheDir());
        try{
            try(FileOutputStream out=new FileOutputStream(scan)){out.write(new byte[]{1,2,3});}
            JSONObject root=data(scan).put("backup_format","study_saathi_backup").put("shared_preferences",new JSONArray());
            try(FileOutputStream out=new FileOutputStream(good)){BackupArchive.write(c,root,out);}
            BackupArchive.verify(good);
            try(InputStream in=new FileInputStream(good);OutputStream out=new FileOutputStream(truncated)){
                byte[] b=new byte[1024];long remaining=good.length()/2;int n;
                while(remaining>0&&(n=in.read(b,0,(int)Math.min(b.length,remaining)))!=-1){out.write(b,0,n);remaining-=n;}
            }
            try{BackupArchive.verify(truncated);fail("Incomplete ZIP accepted");}catch(IOException expected){}
            BackupArchive.verify(good);
        }finally{scan.delete();good.delete();truncated.delete();}
    }

    @Test public void referencedMissingScanCannotPublishFullArchive()throws Exception{
        Context c=ApplicationProvider.getApplicationContext();
        File missing=File.createTempFile("missing-scan-",".jpg",c.getFilesDir());
        assertTrue(missing.delete());
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try{BackupArchive.write(c,data(missing),out);fail("Missing original accepted");}
        catch(IOException expected){assertTrue(expected.getMessage().contains("Full backup incomplete"));}
        assertEquals(0,out.size());
    }

    @Test public void referencedVoiceNoteRestoresByteForByte()throws Exception{
        Context c=ApplicationProvider.getApplicationContext();
        File scan=File.createTempFile("voice-scan-",".jpg",c.getFilesDir());
        String id=java.util.UUID.randomUUID().toString();
        File dir=new File(c.getFilesDir(),"overlay_voice_notes");
        assertTrue(dir.isDirectory()||dir.mkdirs());
        File audio=new File(dir,id+".m4a");
        try{
            try(FileOutputStream f=new FileOutputStream(scan)){f.write(5);}
            try(FileOutputStream f=new FileOutputStream(audio)){f.write(new byte[]{1,2,3,4});}
            JSONArray chats=new JSONArray().put(new JSONObject().put("voiceNotes",new JSONObject().put(id,1000)));
            JSONObject pref=new JSONObject().put("preference_name","study_ai_overlay_preferences")
                    .put("entries",new JSONObject().put("overlay_chats",new JSONObject().put("value",chats.toString())));
            JSONObject original=data(scan).put("shared_preferences",new JSONArray().put(pref));
            JSONObject current=new JSONObject(original.toString());
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            BackupArchive.write(c,original,out);
            assertTrue(audio.delete());
            androidx.sqlite.db.SupportSQLiteDatabase db=(androidx.sqlite.db.SupportSQLiteDatabase)
                    java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class[]{androidx.sqlite.db.SupportSQLiteDatabase.class},(proxy,method,args)->null);
            try(BackupArchive.Loaded loaded=BackupArchive.read(c,new ByteArrayInputStream(out.toByteArray()))){
                assertEquals(2,loaded.assets());
                assertEquals(1,BackupArchive.recover(c,db,loaded,current));
                assertArrayEquals(new byte[]{1,2,3,4},java.nio.file.Files.readAllBytes(audio.toPath()));
            }
            assertTrue(audio.delete());
            try{BackupArchive.write(c,current,new ByteArrayOutputStream());fail("Missing voice recording accepted");}
            catch(IOException expected){assertTrue(expected.getMessage().contains("Full backup incomplete"));}
        }finally{scan.delete();audio.delete();}
    }

    @Test public void migrationPreferencesIncludeLearningDataNotDeviceCredentials(){
        assertTrue(BackupAssetPolicy.isUserPreference("student_doubts"));
        assertTrue(BackupAssetPolicy.isUserPreference("whiteboard_student_12"));
        assertTrue(BackupAssetPolicy.isUserPreference("chapter_page_reader_preferences"));
        assertTrue(BackupAssetPolicy.isUserPreference("school_directory_selections"));
        assertFalse(BackupAssetPolicy.isUserPreference("whiteboard_student_secret"));
        assertFalse(BackupAssetPolicy.isUserPreference("family_workspace_device_secret"));
        assertFalse(BackupAssetPolicy.isUserPreference("drive_auto_backup_device"));
        assertTrue(BackupAssetPolicy.isUserPreferenceKey("focus_timer","study_minutes"));
        assertFalse(BackupAssetPolicy.isUserPreferenceKey("focus_timer","deadline"));
        assertFalse(BackupAssetPolicy.isUserPreferenceKey("focus_timer","asked_notifications"));
    }
}
