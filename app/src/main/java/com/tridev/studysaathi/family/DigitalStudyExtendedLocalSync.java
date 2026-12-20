package com.tridev.studysaathi.family;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.room.InvalidationTracker;
import androidx.work.*;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.tridev.studysaathi.data.local.database.StudySaathiDatabase;
import java.util.*;
import java.util.concurrent.*;

/** Separate debug local-only work; no path to the online publication worker. */
public final class DigitalStudyExtendedLocalSync {
    private static final ScheduledExecutorService EVENTS=Executors.newSingleThreadScheduledExecutor();
    private static final Object LOCK=new Object();
    private static final Set<String> CHANGED=new HashSet<>();
    private static final Set<String> SMART_CHANGED=new HashSet<>();
    private static ScheduledFuture<?> pending;
    private static boolean observing;
    private DigitalStudyExtendedLocalSync(){}

    static Data data(DigitalStudyExtendedConsentStore.Receipt r){
        DigitalStudyExtendedConsentStore.Binding b=r.binding;
        return new Data.Builder().putString("project",b.project).putString("owner",b.owner)
                .putString("host",b.host).putString("link",b.link).putString("student",b.student)
                .putString("recipient",b.recipient).putLong("profile",b.profile).putLong("created",b.created)
                .putString("generation",r.generation).build();
    }
    static DigitalStudyExtendedConsentStore.Binding binding(Data d){
        return new DigitalStudyExtendedConsentStore.Binding(d.getString("project"),d.getString("owner"),
                d.getString("host"),d.getString("link"),d.getString("student"),d.getString("recipient"),
                d.getLong("profile",-1),d.getLong("created",-1));
    }
    static boolean accountsMatch(Context c,DigitalStudyExtendedConsentStore.Binding b){
        try{
            if(!DigitalStudyIntegrationSession.configured())return false;
            FirebaseUser host=FirebaseAuth.getInstance().getCurrentUser();
            FirebaseApp app=DigitalStudyIntegrationSession.open(c);FirebaseAuth auth=FirebaseAuth.getInstance(app);
            FirebaseUser owner=auth.getCurrentUser();
            return host!=null&&owner!=null&&b.host.equals(host.getUid())&&b.owner.equals(owner.getUid())
                    &&b.project.equals(app.getOptions().getProjectId())&&DigitalStudyIntegrationSession.verified(auth);
        }catch(RuntimeException unavailable){return false;}
    }
    static void schedule(Context c,DigitalStudyExtendedConsentStore.Receipt r){
        if(!accountsMatch(c,r.binding))throw new IllegalStateException("Verified accounts required");
        String key=DigitalStudySyncWorker.key(r.binding.project,r.binding.owner,r.binding.link);
        WorkManager manager=WorkManager.getInstance(c);
        manager.enqueueUniquePeriodicWork(key+"-extended-local",ExistingPeriodicWorkPolicy.UPDATE,
                new PeriodicWorkRequest.Builder(DigitalStudyExtendedLocalWorker.class,15,TimeUnit.MINUTES)
                        .setInputData(data(r)).addTag(key).addTag("digital-study-integration").build());
        manager.enqueueUniqueWork(key+"-extended-event",ExistingWorkPolicy.APPEND_OR_REPLACE,
                request(r,key));
        DigitalStudyExtendedPublicationWorker.schedule(c,r);
        start(c);
    }
    private static OneTimeWorkRequest request(DigitalStudyExtendedConsentStore.Receipt r,String key){
        return new OneTimeWorkRequest.Builder(DigitalStudyExtendedLocalWorker.class).setInputData(data(r))
                .addTag(key).addTag("digital-study-integration").build();
    }
    static void start(Context context){
        if(!DigitalStudyIntegrationSession.configured())return;
        Context c=context.getApplicationContext();
        EVENTS.execute(()->{
            try{
                if(new DigitalStudyExtendedConsentStore(c).list().isEmpty())return;
                if(!observing){
                    StudySaathiDatabase.getInstance(c).getInvalidationTracker().addObserver(new InvalidationTracker.Observer(
                            "student_profiles","school_curriculum_profiles","school_subjects","school_books",
                            "school_book_chapters","school_book_chapter_contents","school_book_chapter_pages","quiz_attempts"){
                        @Override public void onInvalidated(@NonNull Set<String> tables){changed(c,tables);}
                    });
                    observing=true;
                }
                changed(c,Collections.singleton("student_profiles"));
            }catch(RuntimeException ignored){/* persisted periodic work remains */}
        });
    }
    private static String examKey(String hostKey,long profile,long created){return hostKey+":"+profile+":"+created;}
    /** Called only after new durable result and matching device-local proof.
     * An event is not consent; selection and accounts are rechecked later. */
    public static void smartExamSaved(Context context,String hostKey,long profile,long created){
        if(!DigitalStudyIntegrationSession.configured()||hostKey==null||!hostKey.matches("[0-9a-f]{64}")||profile<=0||created<=0)return;
        Context c=context.getApplicationContext();
        synchronized(LOCK){
            SMART_CHANGED.add(examKey(hostKey,profile,created));
            debounce(c);
        }
    }
    private static void changed(Context c,Set<String> tables){
        synchronized(LOCK){
            CHANGED.addAll(tables);
            debounce(c);
        }
    }
    private static void debounce(Context c){
        if(pending!=null&&!pending.isDone())return;
        pending=EVENTS.schedule(()->{
            Set<String> changes,smartChanges;
            synchronized(LOCK){
                changes=new HashSet<>(CHANGED);CHANGED.clear();
                smartChanges=new HashSet<>(SMART_CHANGED);SMART_CHANGED.clear();pending=null;
            }
            refresh(c,changes,smartChanges);
        },1500,TimeUnit.MILLISECONDS);
    }
    private static void refresh(Context c,Set<String> changes,Set<String> smartChanges){
        DigitalStudyExtendedConsentStore store=new DigitalStudyExtendedConsentStore(c);
        for(DigitalStudyExtendedConsentStore.Receipt r:store.list()){
            try{
                if(!accountsMatch(c,r.binding))continue;
                boolean exam=r.scopes.contains(DigitalStudyPublicationPolicy.SMART_EXAM)&&smartChanges.contains(
                        examKey(DigitalStudyQuizIdentity.hostKey(r.binding.host),r.binding.profile,r.binding.created));
                boolean room=DigitalStudyExtendedObservation.relevant(DigitalStudyPublicationPolicy.remoteScopes(r.scopes),r.scopes,changes);
                if(!exam&&!room)continue;
                String key=DigitalStudySyncWorker.key(r.binding.project,r.binding.owner,r.binding.link),unique=key+"-extended-event";
                WorkManager manager=WorkManager.getInstance(c);
                boolean waiting=false;
                for(WorkInfo work:manager.getWorkInfosForUniqueWork(unique).get(5,TimeUnit.SECONDS))
                    if(DigitalStudyChangeSync.waiting(work.getState())){waiting=true;break;}
                if(!waiting)store.withCurrent(r,()->accountsMatch(c,r.binding),()->{
                    manager.enqueueUniqueWork(unique,ExistingWorkPolicy.APPEND_OR_REPLACE,request(r,key));return true;
                });
            }catch(InterruptedException interrupted){Thread.currentThread().interrupt();return;}
            catch(Exception ignored){/* fallback */}
        }
    }
}

