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
            boolean cleanupPending=false;
            if("local".equals(type))cleanupPending=writeLocal(c,folder,uid);
            else cleanupPending=uploadCloud(c,uid);
            if(!uid.equals(currentUid()))throw new IOException("Account changed");
            p.edit().putString("status",cleanupPending?"New backup verified · old-file cleanup pending":"Backup completed").putLong("last_success",System.currentTimeMillis()).apply();
            if(auto)BackupSchedule.completed(c,type);
            return Result.success();
        }catch(Exception e){p.edit().putString("status","Backup unsuccessful · check account, folder or network").apply();return Result.failure();}
    }
    private static String currentUid(){FirebaseUser u=FirebaseAuth.getInstance().getCurrentUser();return u==null?"":u.getUid();}
    private void requireLocalSession(Context c,String folder,String uid)throws IOException{
        SharedPreferences p=BackupSchedule.prefs(c,"local");
        if(isStopped()||!uid.equals(currentUid())||!uid.equals(p.getString("uid",""))||!folder.equals(p.getString("folder","")))
            throw new IOException("Account or folder changed; backup cancelled");
    }
    private boolean writeLocal(Context c,String folder,String uid)throws Exception{
        Uri tree=Uri.parse(folder),created=null;
        File staging=File.createTempFile("local-backup-",".zip",c.getCacheDir());
        boolean verified=false;
        BackupRotationJournal journal=new BackupRotationJournal(c,"local",uid,folder);
        try{
            org.json.JSONObject json=new CloudBackupPayloadBuilder(c).buildFullSnapshot();
            if(!uid.isEmpty())json.put("owner_uid",uid);
            try(OutputStream out=new FileOutputStream(staging)){BackupArchive.write(c,json,out);}
            BackupArchive.verify(staging);
            String expected=BackupIntegrity.sha256(staging);
            requireLocalSession(c,folder,uid);
            Uri dir=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
            String name="StudySaathi_Backup_"+System.currentTimeMillis()+"_"+java.util.UUID.randomUUID().toString().substring(0,8);
            // Unfinished files have a separate name; never write over a previous backup.
            created=DocumentsContract.createDocument(c.getContentResolver(),dir,"application/octet-stream",name+".partial");
            if(created==null)throw new IOException("Folder unavailable");
            try(InputStream in=new FileInputStream(staging);OutputStream out=c.getContentResolver().openOutputStream(created,"w")){
                if(out==null)throw new IOException("Cannot open backup");
                byte[] bytes=new byte[65536];int n;while((n=in.read(bytes))!=-1){requireLocalSession(c,folder,uid);out.write(bytes,0,n);}
            }
            requireLocalSession(c,folder,uid);
            try(InputStream in=c.getContentResolver().openInputStream(created)){
                if(in==null||!expected.equals(BackupIntegrity.sha256(in)))throw new IOException("Written backup checksum mismatch");
            }
            Uri published=DocumentsContract.renameDocument(c.getContentResolver(),created,name+".zip");
            if(published==null)throw new IOException("Unable to publish verified backup");
            created=published;
            try(InputStream in=c.getContentResolver().openInputStream(published)){
                if(in==null||!expected.equals(BackupIntegrity.sha256(in)))throw new IOException("Published backup checksum mismatch");
            }
            verified=true; // Never delete this valid file if journal/cleanup subsequently fails.
            requireLocalSession(c,folder,uid);
            String successor=published.toString()+"\n"+expected;
            journal.publishVerified(successor);
            return cleanupLocal(c,folder,uid,journal,successor);
        }catch(Exception e){
            if(!verified&&created!=null)try{DocumentsContract.deleteDocument(c.getContentResolver(),created);}catch(Exception ignored){}
            throw e;
        }finally{staging.delete();}
    }
    private boolean cleanupLocal(Context c,String folder,String uid,BackupRotationJournal journal,String successor){
        boolean pending=false;
        for(String old:journal.pending()){
            try{
                requireLocalSession(c,folder,uid);
                if(!journal.mayDelete(successor,old))continue;
                int separator=old.lastIndexOf('\n');if(separator<0)throw new IOException("Invalid backup journal");
                Uri uri=Uri.parse(old.substring(0,separator));
                // Do not delete a user-renamed/replaced file or anything outside the selected tree.
                Uri tree=Uri.parse(folder);
                if(!java.util.Objects.equals(tree.getAuthority(),uri.getAuthority())
                        ||!DocumentsContract.getTreeDocumentId(tree).equals(DocumentsContract.getTreeDocumentId(uri)))throw new IOException("Folder mismatch");
                String expected=old.substring(separator+1);
                try(InputStream in=c.getContentResolver().openInputStream(uri)){
                    if(in==null||!expected.equals(BackupIntegrity.sha256(in)))throw new IOException("Old file changed, not deleting");
                }
                requireLocalSession(c,folder,uid);
                int currentSeparator=successor.lastIndexOf('\n');
                if(currentSeparator<0)throw new IOException("Missing verified successor");
                try(InputStream in=c.getContentResolver().openInputStream(Uri.parse(successor.substring(0,currentSeparator)))){
                    if(in==null||!successor.substring(currentSeparator+1).equals(BackupIntegrity.sha256(in)))throw new IOException("New backup no longer verified");
                }
                requireLocalSession(c,folder,uid);
                if(!journal.mayDelete(successor,old))continue;
                if(!DocumentsContract.deleteDocument(c.getContentResolver(),uri))throw new IOException("Old file cleanup unavailable");
                journal.acknowledgeDeletion(old);
            }catch(Exception ignored){pending=true;}
        }
        return pending||!journal.pending().isEmpty();
    }
    private boolean uploadCloud(Context c,String uid)throws Exception{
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
        java.util.concurrent.atomic.AtomicBoolean pending=new java.util.concurrent.atomic.AtomicBoolean();
        uploader.uploadLatestRegularBackup(user,payload,new CloudBackupUploader.UploadCallback(){
            @Override public void onSuccess(@NonNull CloudBackupUploader.UploadResult result){pending.set(result.isCleanupPending());done.countDown();}
            @Override public void onError(@NonNull Exception e){error.set(e);done.countDown();}
        });
        if(!done.await(7,TimeUnit.MINUTES)||error.get()!=null)throw new IOException("Cloud upload failed or pending");
        return pending.get();
    }
}
