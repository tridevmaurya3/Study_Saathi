package com.tridev.studysaathi.backup;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.work.*;
import java.time.*;
import java.util.concurrent.TimeUnit;

/** Device-only scheduling configuration; never included in an exported archive. */
public final class BackupSchedule {
    private BackupSchedule() {}
    public static SharedPreferences prefs(Context c,String type) {
        return c.getSharedPreferences("backup_schedule_device_"+type,Context.MODE_PRIVATE);
    }
    public static String frequency(SharedPreferences p) {return p.getString("frequency","Daily");}
    public static int hour(SharedPreferences p) {return p.getInt("hour",2);}
    public static int minute(SharedPreferences p) {return p.getInt("minute",0);}
    public static boolean due(Context c,String type) {
        SharedPreferences p=prefs(c,type);
        long last=p.getLong("last_auto",0);
        LocalDate previous=last==0?null:Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault()).toLocalDate();
        String frequency=frequency(p);
        if(p.contains("calendar_start")&&("Weekly".equals(frequency)||"Monthly".equals(frequency))){
            return BackupTiming.isCalendarDue(frequency,p.getInt("weekday",1),p.getInt("monthday",1),
                LocalDate.ofEpochDay(p.getLong("calendar_start",LocalDate.now().toEpochDay())),previous,LocalDate.now());
        }
        return BackupTiming.isDue(frequency,p.getInt("custom_days",2),previous,LocalDate.now());
    }
    public static void completed(Context c,String type) {prefs(c,type).edit().putLong("last_auto",System.currentTimeMillis()).apply();}
    public static Constraints constraints(Context c,String type) {
        SharedPreferences p=prefs(c,type);
        boolean wifi=p.getBoolean("wifi",false);
        return new Constraints.Builder().setRequiredNetworkType(wifi?NetworkType.CONNECTED:"local".equals(type)?NetworkType.NOT_REQUIRED:NetworkType.CONNECTED)
                .setRequiresCharging(p.getBoolean("charging",false)).setRequiresBatteryNotLow(p.getBoolean("battery",true)).build();
    }
    public static boolean wifiReady(Context c,String type) {
        if(!prefs(c,type).getBoolean("wifi",false))return true;
        android.net.ConnectivityManager cm=(android.net.ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);
        android.net.NetworkCapabilities caps=cm==null?null:cm.getNetworkCapabilities(cm.getActiveNetwork());
        return caps!=null&&caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI);
    }
    public static PeriodicWorkRequest periodic(Context c,String type,Class<? extends ListenableWorker> worker,Data data) {
        SharedPreferences p=prefs(c,type);
        return new PeriodicWorkRequest.Builder(worker,24,TimeUnit.HOURS)
                .setInitialDelay(BackupTiming.delayMillis(ZonedDateTime.now(),hour(p),minute(p)),TimeUnit.MILLISECONDS)
                .setConstraints(constraints(c,type)).setInputData(data).build();
    }
    public static void schedule(Context c,String type) {
        SharedPreferences p=prefs(c,type);
        WorkManager wm=WorkManager.getInstance(c);
        String name="backup_schedule_"+type;
        if(!p.getBoolean("enabled",false)){wm.cancelUniqueWork(name);return;}
        Data data=new Data.Builder().putString("type",type).putBoolean("automatic",true)
                .putString("uid",p.getString("uid","")).putString("folder",p.getString("folder","")).build();
        wm.enqueueUniquePeriodicWork(name,ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,periodic(c,type,DestinationBackupWorker.class,data));
    }
    public static void now(Context c,String type) {
        SharedPreferences p=prefs(c,type);
        Data data=new Data.Builder().putString("type",type).putString("uid",p.getString("uid",""))
                .putString("folder",p.getString("folder","")).build();
        Constraints cons=new Constraints.Builder().setRequiredNetworkType("local".equals(type)?NetworkType.NOT_REQUIRED:NetworkType.CONNECTED).build();
        WorkManager.getInstance(c).enqueueUniqueWork("backup_now_"+type,ExistingWorkPolicy.KEEP,
                new OneTimeWorkRequest.Builder(DestinationBackupWorker.class).setInputData(data).setConstraints(cons).build());
    }
}
