package com.tridev.studysaathi.backup;

import android.accounts.Account;
import android.content.Context;
import android.content.SharedPreferences;
import androidx.work.*;
import com.google.android.gms.auth.api.identity.AuthorizationRequest;
import com.google.android.gms.auth.api.identity.AuthorizationResult;
import com.google.android.gms.common.api.Scope;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import java.util.Collections;
import java.util.concurrent.TimeUnit;

/** Device-only, account-bound schedule. Tokens are never written to a backup. */
public final class DriveAutoBackup {
    public static final String SCOPE="https://www.googleapis.com/auth/drive.file";
    private static final String PREF="drive_auto_backup_device";
    private static final String DAILY="study_saathi_drive_daily", NOW="study_saathi_drive_now";
    private DriveAutoBackup(){}
    public static SharedPreferences preferences(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
    public static FirebaseUser currentUser(){FirebaseUser u=FirebaseAuth.getInstance().getCurrentUser();return u!=null&&u.isEmailVerified()&&u.getEmail()!=null?u:null;}
    public static AuthorizationRequest request(String email){
        return AuthorizationRequest.builder().setAccount(new Account(email,"com.google"))
                .setRequestedScopes(Collections.singletonList(new Scope(SCOPE))).build();
    }
    public static boolean granted(AuthorizationResult r){
        return r!=null&&!r.hasResolution()&&r.getAccessToken()!=null&&!r.getAccessToken().isEmpty()
                &&r.getGrantedScopes()!=null&&r.getGrantedScopes().contains(SCOPE);
    }
    public static String selectedEmail(Context c){
        return preferences(c).getString("selected_email","");
    }
    public static boolean enabled(Context c){
        FirebaseUser u=currentUser();
        SharedPreferences p=preferences(c);
        return u!=null&&p.getBoolean("enabled",false)&&u.getUid().equals(p.getString("uid",""))
                &&!selectedEmail(c).isEmpty()&&!p.getString("selection_id","").isEmpty();
    }
    public static boolean matches(Context c,String uid,String email,String selection){
        FirebaseUser u=currentUser();
        return u!=null&&uid.equals(u.getUid())&&enabled(c)&&email!=null&&email.equals(selectedEmail(c))
                &&selection!=null&&selection.equals(preferences(c).getString("selection_id",""));
    }
    public static synchronized void enable(Context c,FirebaseUser u,String email){
        FirebaseUser signedIn=currentUser();
        if(u==null||signedIn==null||!u.getUid().equals(signedIn.getUid())||email==null||email.trim().isEmpty())
            throw new IllegalStateException("Account changed or Drive account not selected");
        String selected=email.trim();
        SharedPreferences p=preferences(c);
        if(!u.getUid().equals(p.getString("uid",""))||!selected.equals(selectedEmail(c)))p.edit().clear().commit();
        String selection=java.util.UUID.randomUUID().toString();
        p.edit().putString("uid",u.getUid()).putString("selected_email",selected)
                .putString("selection_id",selection).putBoolean("enabled",true)
                .putString("status","Scheduled").commit();
        Constraints constraints=new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build();
        PeriodicWorkRequest daily=new PeriodicWorkRequest.Builder(DriveBackupWorker.class,24,TimeUnit.HOURS)
                .setInitialDelay(24,TimeUnit.HOURS).setConstraints(constraints)
                .setInputData(workData(u.getUid(),selected,selection)).build();
        WorkManager.getInstance(c).enqueueUniquePeriodicWork(DAILY,ExistingPeriodicWorkPolicy.UPDATE,daily);
        enqueueNow(c,ExistingWorkPolicy.REPLACE);
    }
    private static Data workData(String uid,String email,String selection){
        return new Data.Builder().putString("uid",uid).putString("drive_email",email)
                .putString("selection_id",selection).build();
    }
    public static void runNow(Context c){enqueueNow(c,ExistingWorkPolicy.KEEP);}
    private static synchronized void enqueueNow(Context c,ExistingWorkPolicy policy){
        if(!enabled(c))return;
        SharedPreferences p=preferences(c);
        Constraints constraints=new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
        OneTimeWorkRequest job=new OneTimeWorkRequest.Builder(DriveBackupWorker.class).setConstraints(constraints)
                .setInputData(workData(p.getString("uid",""),selectedEmail(c),p.getString("selection_id",""))).build();
        WorkManager.getInstance(c).enqueueUniqueWork(NOW,policy,job);
    }
    public static synchronized void disable(Context c){
        preferences(c).edit().putBoolean("enabled",false).remove("selection_id").putString("status","Disabled").commit();
        WorkManager wm=WorkManager.getInstance(c);wm.cancelUniqueWork(DAILY);wm.cancelUniqueWork(NOW);
    }
    public static synchronized void status(Context c,String uid,String email,String selection,String status){
        if(matches(c,uid,email,selection))preferences(c).edit().putString("status",status).apply();
    }
    public static synchronized void success(Context c,String uid,String email,String selection,String fileId,long bytes){
        if(matches(c,uid,email,selection))preferences(c).edit().putString("status","Backup verified")
                .putLong("last_success",System.currentTimeMillis()).putLong("bytes",bytes).putString("last_file_id",fileId).commit();
    }
}
