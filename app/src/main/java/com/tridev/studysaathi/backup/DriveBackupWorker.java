package com.tridev.studysaathi.backup;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import com.google.android.gms.auth.api.identity.AuthorizationResult;
import com.google.android.gms.auth.api.identity.Identity;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseUser;
import com.tridev.studysaathi.cloud.CloudBackupPayloadBuilder;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Uploads a fresh verified archive, records it durably, then removes only previous managed backups. */
public final class DriveBackupWorker extends Worker {
    private static final Object LOCK=new Object();
    private static final String ENDPOINT="https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&fields=id,size,md5Checksum";
    public DriveBackupWorker(@NonNull Context context,@NonNull WorkerParameters params){super(context,params);}
    @NonNull @Override public Result doWork(){
        synchronized(LOCK){ return backup(); }
    }
    private Result backup(){
        Context c=getApplicationContext();String uid=getInputData().getString("uid");
        String email=getInputData().getString("drive_email"), selection=getInputData().getString("selection_id");
        if(uid==null||!DriveAutoBackup.matches(c,uid,email,selection)||isStopped())return Result.success();
        boolean automatic=getInputData().getBoolean("automatic",false);
        if(automatic&&(!DriveAutoBackup.enabled(c)||!BackupSchedule.due(c,"drive")))return Result.success();
        if(automatic&&!BackupSchedule.wifiReady(c,"drive"))return retry();
        File archive=null;
        try{
            FirebaseUser u=DriveAutoBackup.currentUser();
            if(u==null||!uid.equals(u.getUid()))return Result.success();
            DriveAutoBackup.status(c,uid,email,selection,"Authorizing Google Drive");
            AuthorizationResult grant=Tasks.await(Identity.getAuthorizationClient(c).authorize(DriveAutoBackup.request(email)),60,TimeUnit.SECONDS);
            if(!DriveAutoBackup.granted(grant)){
                DriveAutoBackup.status(c,uid,email,selection,"Permission required · reconnect Google Drive");
                return Result.success();
            }
            requireSession(uid,email,selection);
            DriveAutoBackup.status(c,uid,email,selection,"Preparing full backup");
            JSONObject data=new CloudBackupPayloadBuilder(c).buildFullSnapshot();
            data.put("owner_uid",uid);
            archive=File.createTempFile("drive-backup-",".zip",c.getCacheDir());
            try(OutputStream out=new FileOutputStream(archive)){BackupArchive.write(c,data,out);}
            BackupArchive.verify(archive);
            requireSession(uid,email,selection);
            DriveAutoBackup.status(c,uid,email,selection,"Uploading full backup");
            String stamp=new SimpleDateFormat("yyyyMMdd_HHmmss",Locale.US).format(new Date());
            String name="StudySaathi_Backup_"+stamp+"_"+getId().toString().substring(0,8)+".zip";
            BackupRotationJournal journal=new BackupRotationJournal(c,"drive",uid,email);
            // Migrate only the exact previous file ID already stored for this account.
            journal.adoptPrevious(DriveAutoBackup.preferences(c).getString("last_file_id",""));
            String id=upload(uid,email,selection,grant.getAccessToken(),archive,name);
            requireSession(uid,email,selection);
            journal.publishVerified(id);
            DriveAutoBackup.success(c,uid,email,selection,id,archive.length());
            boolean pending=cleanupDrive(uid,email,selection,grant.getAccessToken(),journal,id);
            DriveAutoBackup.status(c,uid,email,selection,pending?"Backup verified · old-file cleanup pending":"Backup verified · managed rotation complete");
            if(automatic)BackupSchedule.completed(c,"drive");
            return Result.success();
        }catch(DriveHttpException failure){
            DriveAutoBackup.status(c,uid,email,selection,failure.code==401?"Permission expired · reconnect Google Drive":
                    failure.code==403?"Drive permission, API or storage limit · check account":"Drive upload failed · HTTP "+failure.code);
            return failure.code==408||failure.code==429||failure.code>=500?retry():Result.failure();
        }catch(Exception failure){
            if(!DriveAutoBackup.matches(c,uid,email,selection)||isStopped())return Result.success();
            DriveAutoBackup.status(c,uid,email,selection,"Backup interrupted · retry pending");
            return retry();
        }finally{if(archive!=null)archive.delete();}
    }
    private Result retry(){return getRunAttemptCount()<3?Result.retry():Result.failure();}
    private void requireSession(String uid,String email,String selection)throws IOException{
        if(isStopped()||!DriveAutoBackup.matches(getApplicationContext(),uid,email,selection))throw new IOException("Account changed or backup cancelled");
    }
    private HttpURLConnection connection(URL url,String method)throws IOException{
        if(!"https".equals(url.getProtocol())||!"www.googleapis.com".equalsIgnoreCase(url.getHost())
                ||url.getUserInfo()!=null||(url.getPort()!=-1&&url.getPort()!=443))throw new IOException("Invalid Drive upload URL");
        HttpURLConnection c=(HttpURLConnection)url.openConnection();
        c.setConnectTimeout(30_000);c.setReadTimeout(90_000);c.setInstanceFollowRedirects(false);c.setRequestMethod(method);c.setDoOutput(true);
        return c;
    }
    private static void check(HttpURLConnection c)throws IOException{
        int code=c.getResponseCode();if(code<200||code>=300)throw new DriveHttpException(code);
    }
    private String upload(String uid,String email,String selection,String token,File file,String name)throws Exception{
        JSONObject metadata=new JSONObject().put("name",name).put("mimeType","application/zip")
                .put("appProperties",new JSONObject().put("source","StudySaathi-AutoBackup").put("rotationScope",BackupRotationJournal.scopeKey("drive",uid,email)));
        byte[] body=metadata.toString().getBytes(StandardCharsets.UTF_8);
        HttpURLConnection start=connection(new URL(ENDPOINT),"POST");
        String location;
        try{
            start.setRequestProperty("Authorization","Bearer "+token);
            start.setRequestProperty("Content-Type","application/json; charset=UTF-8");
            start.setRequestProperty("X-Upload-Content-Type","application/zip");
            start.setRequestProperty("X-Upload-Content-Length",Long.toString(file.length()));
            start.setFixedLengthStreamingMode(body.length);
            try(OutputStream out=start.getOutputStream()){out.write(body);}
            check(start);location=start.getHeaderField("Location");
            if(location==null)throw new IOException("No upload session");
        }finally{start.disconnect();}
        requireSession(uid,email,selection);
        HttpURLConnection put=connection(new URL(location),"PUT");MessageDigest md5=MessageDigest.getInstance("MD5");
        try{
            put.setRequestProperty("Authorization","Bearer "+token);
            put.setRequestProperty("Content-Type","application/zip");put.setFixedLengthStreamingMode(file.length());
            try(InputStream in=new FileInputStream(file);OutputStream out=put.getOutputStream()){
                byte[] buf=new byte[64*1024];int n;while((n=in.read(buf))!=-1){requireSession(uid,email,selection);out.write(buf,0,n);md5.update(buf,0,n);}
            }
            check(put);
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(InputStream in=put.getInputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(bytes.size()+n>65536)throw new IOException("Invalid Drive response");bytes.write(b,0,n);}}
            JSONObject response=new JSONObject(bytes.toString("UTF-8"));
            StringBuilder digest=new StringBuilder();for(byte b:md5.digest())digest.append(String.format(Locale.US,"%02x",b&255));
            if(response.optLong("size",-1)!=file.length()||!digest.toString().equalsIgnoreCase(response.optString("md5Checksum"))||response.optString("id").isEmpty())throw new IOException("Drive archive verification failed");
            return response.getString("id");
        }finally{put.disconnect();}
    }
    private boolean cleanupDrive(String uid,String email,String selection,String token,BackupRotationJournal journal,String successor){
        boolean pending=false;
        for(String old:journal.pending()){
            try{
                requireSession(uid,email,selection);
                if(!journal.mayDelete(successor,old))continue;
                if(!old.matches("[A-Za-z0-9_-]{1,256}"))throw new IOException("Invalid managed file ID");
                String endpoint="https://www.googleapis.com/drive/v3/files/"+old;
                HttpURLConnection get=(HttpURLConnection)new URL(endpoint+"?fields=id,name,mimeType,ownedByMe,appProperties").openConnection();
                get.setConnectTimeout(30000);get.setReadTimeout(30000);get.setInstanceFollowRedirects(false);
                get.setRequestProperty("Authorization","Bearer "+token);
                boolean absent=false;
                try{
                    if(get.getResponseCode()==404)absent=true;
                    else{
                        check(get);
                        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                        try(InputStream in=get.getInputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(bytes.size()+n>65536)throw new IOException("Invalid Drive metadata");bytes.write(b,0,n);}}
                        JSONObject info=new JSONObject(bytes.toString("UTF-8")),props=info.optJSONObject("appProperties");
                        String scope=props==null?"":props.optString("rotationScope");
                        if(!old.equals(info.optString("id"))||!info.optBoolean("ownedByMe")||!"application/zip".equals(info.optString("mimeType"))
                                ||!info.optString("name").startsWith("StudySaathi_Backup_")||props==null||!"StudySaathi-AutoBackup".equals(props.optString("source"))
                                ||(!scope.isEmpty()&&!scope.equals(BackupRotationJournal.scopeKey("drive",uid,email))))
                            throw new IOException("Previous file ownership cannot be verified");
                    }
                }finally{get.disconnect();}
                requireSession(uid,email,selection);
                if(!journal.mayDelete(successor,old))continue;
                if(!absent){
                    HttpURLConnection del=(HttpURLConnection)new URL(endpoint).openConnection();
                    del.setRequestMethod("DELETE");del.setConnectTimeout(30000);del.setReadTimeout(30000);del.setInstanceFollowRedirects(false);
                    del.setRequestProperty("Authorization","Bearer "+token);
                    try{int code=del.getResponseCode();if(code!=404&&(code<200||code>=300))throw new DriveHttpException(code);}
                    finally{del.disconnect();}
                }
                journal.acknowledgeDeletion(old);
            }catch(Exception ignored){pending=true;}
        }
        return pending||!journal.pending().isEmpty();
    }
    private static final class DriveHttpException extends IOException{
        final int code;DriveHttpException(int code){super("Drive HTTP "+code);this.code=code;}
    }
}

