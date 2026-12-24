package com.tridev.studysaathi.family;

import android.content.Context;
import android.util.AtomicFile;
import androidx.annotation.NonNull;
import androidx.work.*;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.tridev.studysaathi.SmartMappingTransport;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import org.json.*;

/** Independent opt-in scheduler. No legacy job, backup, or source tables modified. */
public final class SmartMappingSyncWorker extends Worker {
    private static final Object LOCK=new Object();
    public SmartMappingSyncWorker(@NonNull Context c,@NonNull WorkerParameters p){super(c,p);}
    private static String key(String host,String shared,String student){return "smart-mapping-"+DigitalStudyTextChunks.digest(host+":"+shared+":"+student);}
    private static AtomicFile marker(Context c,String key){return new AtomicFile(new File(c.getNoBackupFilesDir(),key+".consent"));}
    private static String consent(long generation,long profile,long created){return generation+":"+profile+":"+created;}
    private static boolean optedIn(Context c,String key,String expected){
        try{return expected.equals(new String(marker(c,key).readFully(),StandardCharsets.UTF_8));}catch(IOException e){return false;}
    }
    public static boolean enabled(Context c,SmartMappingTransport t,String student,long generation,long profile,long created){
        return t.current()&&optedIn(c,key(t.hostUid(),t.sharedUid(),student),consent(generation,profile,created));
    }
    public static void schedule(Context c,SmartMappingTransport t,String student,long generation,long profile,long created)throws Exception{
        if(!t.current()||!DigitalStudyPairingRepository.validId(student)||generation<=0||profile<=0||created<=0)throw new IllegalStateException();
        String key=key(t.hostUid(),t.sharedUid(),student);
        AtomicFile f=marker(c,key);FileOutputStream out=f.startWrite();
        try{out.write(consent(generation,profile,created).getBytes(StandardCharsets.UTF_8));f.finishWrite(out);}catch(IOException e){f.failWrite(out);throw e;}
        Data data=new Data.Builder().putString("host",t.hostUid()).putString("shared",t.sharedUid()).putString("student",student)
                .putLong("generation",generation).putLong("profile",profile).putLong("created",created).build();
        Constraints constraints=new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
        WorkManager wm=WorkManager.getInstance(c);
        wm.enqueueUniquePeriodicWork(key,ExistingPeriodicWorkPolicy.UPDATE,new PeriodicWorkRequest.Builder(SmartMappingSyncWorker.class,15,TimeUnit.MINUTES)
                .setInputData(data).setConstraints(constraints).addTag(key).addTag("smart-member-mapping").build());
        wm.enqueueUniqueWork(key+"-now",ExistingWorkPolicy.KEEP,new OneTimeWorkRequest.Builder(SmartMappingSyncWorker.class)
                .setInputData(data).setConstraints(constraints).addTag(key).addTag("smart-member-mapping").build());
    }
    public static void stop(Context c,SmartMappingTransport t,String student){
        String key=key(t.hostUid(),t.sharedUid(),student);marker(c,key).delete();WorkManager.getInstance(c).cancelAllWorkByTag(key);
    }
    public static void stopAll(Context c){
        // Only new feature consent markers and jobs, never legacy backups or data.
        File[] files=c.getNoBackupFilesDir().listFiles((dir,name)->name.matches("smart-mapping-[a-f0-9]{64}\\.consent(?:\\.bak|\\.new)?"));
        if(files!=null)for(File file:files)file.delete();
        WorkManager.getInstance(c).cancelAllWorkByTag("smart-member-mapping");
    }
    @NonNull @Override public Result doWork(){
        synchronized(LOCK){
            if(!SmartMappingTransport.ENABLED||isStopped())return Result.success();
            Context c=getApplicationContext();
            try{
                Data d=getInputData();String host=d.getString("host"),shared=d.getString("shared"),student=d.getString("student");
                long generation=d.getLong("generation",0),profile=d.getLong("profile",0),created=d.getLong("created",0);
                if(host==null||shared==null||!DigitalStudyPairingRepository.validId(student)||generation<=0||profile<=0||created<=0)return Result.failure();
                String key=key(host,shared,student),expected=consent(generation,profile,created);
                if(!optedIn(c,key,expected))return Result.success();
                FirebaseApp app=DigitalStudyIntegrationSession.open(c);
                SmartMappingTransport transport=new SmartMappingTransport(FirebaseAuth.getInstance(),FirebaseAuth.getInstance(app),false);
                if(!host.equals(transport.hostUid())||!shared.equals(transport.sharedUid())||
                  !student.equals(SmartMappingLocalSource.known(c,app,shared,profile,created)))return Result.success();
                JSONObject result=transport.post("source-status",SmartMappingTransport.object("student",student));
                if(!result.optBoolean("mapped",false)||result.getLong("generation")!=generation)return Result.success();
                JSONObject b=result.getJSONObject("binding");
                if(!SmartMappingSyncFence.matches(host,shared,student,generation,transport.hostUid(),b.getString("shared"),b.getString("student"),result.getLong("generation"),transport.current(),optedIn(c,key,expected),isStopped()))return Result.success();
                if(isStopped()||!transport.current()||!optedIn(c,key,expected))return Result.success();
                JSONObject payload=SmartMappingLocalSource.snapshot(c,profile,created,result.getJSONArray("scopes"));
                if(isStopped()||!transport.current()||!optedIn(c,key,expected))return Result.success();
                transport.post("publish",new JSONObject().put("binding",b).put("generation",generation)
                          .put("expectedSequence",result.getLong("sequence")).put("payload",payload));
                return Result.success();
            }catch(Exception unavailable){
                // Fail closed; next scheduled interval rechecks all permissions. No queue of old data.
                return Result.success();
            }
        }
    }
}
