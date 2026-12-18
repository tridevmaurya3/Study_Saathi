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
    public static boolean enabled(Context c){
        FirebaseUser u=currentUser();return u!=null&&preferences(c).getBoolean("enabled",false)&&u.getUid().equals(preferences(c).getString("uid",""));
    }
    public static boolean matches(Context c,String uid){
        FirebaseUser u=currentUser();return u!=null&&uid.equals(u.getUid())&&enabled(c);
    }
    public static void enable(Context c,FirebaseUser u){
        if(u==null||currentUser()==null||!u.getUid().equals(currentUser().getUid()))throw new IllegalStateException("Account changed");
        if(!u.getUid().equals(preferences(c).getString("uid","")))preferences(c).edit().clear().commit();
        preferences(c).edit().putString("uid",u.getUid()).putString("email",u.getEmail()).putBoolean("enabled",true)
                .putString("status","Scheduled").commit();
        Constraints constraints=new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build();
        PeriodicWorkRequest daily=new PeriodicWorkRequest.Builder(DriveBackupWorker.class,24,TimeUnit.HOURS)
                .setInitialDelay(24,TimeUnit.HOURS).setConstraints(constraints)
                .setInputData(new Data.Builder().putString("uid",u.getUid()).build()).build();
        WorkManager.getInstance(c).enqueueUniquePeriodicWork(DAILY,ExistingPeriodicWorkPolicy.UPDATE,daily);
        runNow(c);
    }
    public static void runNow(Context c){
        if(!enabled(c))return;
        String uid=preferences(c).getString("uid","");
        Constraints constraints=new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
        OneTimeWorkRequest job=new OneTimeWorkRequest.Builder(DriveBackupWorker.class).setConstraints(constraints)
                .setInputData(new Data.Builder().putString("uid",uid).build()).build();
        WorkManager.getInstance(c).enqueueUniqueWork(NOW,ExistingWorkPolicy.KEEP,job);
    }
    public static void disable(Context c){
        preferences(c).edit().putBoolean("enabled",false).putString("status","Disabled").commit();
        WorkManager wm=WorkManager.getInstance(c);wm.cancelUniqueWork(DAILY);wm.cancelUniqueWork(NOW);
    }
    public static void status(Context c,String uid,String status){
        if(matches(c,uid))preferences(c).edit().putString("status",status).apply();
    }
    public static void success(Context c,String uid,String fileId,long bytes){
        if(matches(c,uid))preferences(c).edit().putString("status","Backup verified")
                .putLong("last_success",System.currentTimeMillis()).putLong("bytes",bytes).putString("last_file_id",fileId).commit();
    }
}
