package com.tridev.studysaathi.backup;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.DocumentsContract;
import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.tridev.studysaathi.cloud.CloudBackupPayloadBuilder;
import com.tridev.studysaathi.cloud.CloudBackupUploader;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

public final class DestinationBackupWorker extends Worker {
    private static final Object LOCK=new Object();
    public DestinationBackupWorker(@NonNull Context c,@NonNull WorkerParameters p){super(c,p);}
    @NonNull @Override public Result doWork(){synchronized(LOCK){return execute();}}
    private Result execute(){
        Context c=getApplicationContext();String type=getInputData().getString("type");
        if(!"local".equals(type)&&!"cloud".equals(type))return Result.failure();
        SharedPreferences p=BackupSchedule.prefs(c,type);
        boolean auto=getInputData().getBoolean("automatic",false);
        String uid=getInputData().getString("uid"),folder=getInputData().getString("folder");
        if(auto&&(!p.getBoolean("enabled",false)||!BackupSchedule.due(c,type)))return Result.success();
        if(auto&&!BackupSchedule.wifiReady(c,type))return Result.retry();
        if(uid==null||!uid.equals(p.getString("uid",""))||!uid.equals(currentUid()))return Result.failure();
        if("local".equals(type)&&(folder==null||folder.isEmpty()||!folder.equals(p.getString("folder",""))))return Result.failure();
        p.edit().putString("status","Preparing backup").apply();
        try{
            if("local".equals(type))writeLocal(c,folder,uid);
            else uploadCloud(c,uid);
            if(!uid.equals(currentUid()))throw new IOException("Account changed");
            p.edit().putString("status","Backup completed").putLong("last_success",System.currentTimeMillis()).apply();
            if(auto)BackupSchedule.completed(c,type);
            return Result.success();
        }catch(Exception e){p.edit().putString("status","Backup unsuccessful · check account, folder or network").apply();return Result.failure();}
    }
    private static String currentUid(){FirebaseUser u=FirebaseAuth.getInstance().getCurrentUser();return u==null?"":u.getUid();}
    private void writeLocal(Context c,String folder,String uid)throws Exception{
        Uri tree=Uri.parse(folder),created=null;File staging=File.createTempFile("local-backup-",".zip",c.getCacheDir());
        try{
            org.json.JSONObject json=new CloudBackupPayloadBuilder(c).buildFullSnapshot();
            if(!uid.isEmpty())json.put("owner_uid",uid);
            try(OutputStream out=new FileOutputStream(staging)){BackupArchive.write(c,json,out);}
            if(isStopped()||!uid.equals(currentUid()))throw new IOException("Account changed");
            Uri dir=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
            created=DocumentsContract.createDocument(c.getContentResolver(),dir,"application/zip","StudySaathi_Backup_"+System.currentTimeMillis()+".zip");
            if(created==null)throw new IOException("Folder unavailable");
            try(InputStream in=new FileInputStream(staging);OutputStream out=c.getContentResolver().openOutputStream(created,"w")){
                if(out==null)throw new IOException("Cannot open backup");
                byte[] bytes=new byte[65536];int n;while((n=in.read(bytes))!=-1){if(isStopped()||!uid.equals(currentUid()))throw new IOException("Cancelled");out.write(bytes,0,n);}
            }
        }catch(Exception e){if(created!=null)try{DocumentsContract.deleteDocument(c.getContentResolver(),created);}catch(Exception ignored){}throw e;}
        finally{staging.delete();}
    }
    private void uploadCloud(Context c,String uid)throws Exception{
        FirebaseUser user=FirebaseAuth.getInstance().getCurrentUser();
        if(user==null||!user.isEmailVerified()||!uid.equals(user.getUid()))throw new IOException("Verified account required");
        CloudBackupUploader uploader=new CloudBackupUploader();
        CountDownLatch metadata=new CountDownLatch(1);
        AtomicReference<Exception> error=new AtomicReference<>();
        uploader.loadLatestBackupMetadata(user,new CloudBackupUploader.MetadataCallback(){
            @Override public void onLoaded(CloudBackupUploader.CloudBackupMetadata info){if(info!=null&&info.isClientSideEncrypted())error.set(new IOException("Encrypted backup requires manual restore/backup"));metadata.countDown();}
            @Override public void onError(@NonNull Exception e){error.set(e);metadata.countDown();}
        });
        if(!metadata.await(90,TimeUnit.SECONDS)||error.get()!=null)throw new IOException("Cloud metadata unavailable or protected");
        CloudBackupPayloadBuilder.CloudBackupPayload payload=new CloudBackupPayloadBuilder(c).build();
        if(isStopped()||!uid.equals(currentUid()))throw new IOException("Cancelled");
        CountDownLatch done=new CountDownLatch(1);
        uploader.uploadLatestBackup(user,payload,new CloudBackupUploader.UploadCallback(){
            @Override public void onSuccess(@NonNull CloudBackupUploader.UploadResult result){done.countDown();}
            @Override public void onError(@NonNull Exception e){error.set(e);done.countDown();}
        });
        if(!done.await(7,TimeUnit.MINUTES)||error.get()!=null)throw new IOException("Cloud upload failed or pending");
    }
}
