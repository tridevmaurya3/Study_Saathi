package com.tridev.studysaathi.data.notes;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import com.tridev.studysaathi.*;
import com.tridev.studysaathi.data.notes.StudyNotesStore.Note;
import com.tridev.studysaathi.data.repository.StudentProfileRepository;
import com.tridev.studysaathi.data.local.entity.StudentProfileEntity;
import java.util.*;

public final class StudyNoteReminder extends BroadcastReceiver {
 private static final String CHANNEL="study_note_reminders_v2";
 private static Intent intent(Context c,Note n,String action){return new Intent(c,StudyNoteReminder.class).setAction(action).setData(Uri.parse("studysaathi://note/"+action+"/"+n.profile+"/"+n.id)).putExtra("profile",n.profile).putExtra("note",n.id);}
 private static PendingIntent pending(Context c,Note n,String action){return PendingIntent.getBroadcast(c,0,intent(c,n,action),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 private static long due(Note n){return n.snoozeUntil>0?n.snoozeUntil:n.reminder>0?n.reminder-n.before*60000L:0;}
 public static void cancel(Context c,Note n){AlarmManager a=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);if(a!=null)a.cancel(pending(c,n,"ring"));}
 public static void schedule(Context c,Note n){cancel(c,n);long when=due(n);if(when<=0||n.deleted||n.archived)return;AlarmManager a=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);if(a!=null)a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,Math.max(when,System.currentTimeMillis()+1000),pending(c,n,"ring"));}
 public static void respond(Context c,long profile,String id,boolean snooze){StudyNotesStore store=new StudyNotesStore(c);Note n=store.find(profile,id);if(n==null||n.deleted||n.archived)return;NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);if(nm!=null)nm.cancel(id.hashCode());if(snooze){n.snoozeUntil=System.currentTimeMillis()+Math.max(1,n.snooze)*60000L;store.save(n);schedule(c,n);}}
 @Override public void onReceive(Context c,Intent i){if(Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())){PendingResult pending=goAsync();new StudentProfileRepository(c).getAllProfiles(new StudentProfileRepository.ProfilesCallback(){public void onSuccess(@NonNull List<StudentProfileEntity> profiles){try{StudyNotesStore store=new StudyNotesStore(c);for(StudentProfileEntity p:profiles)for(Note n:store.list(p.getProfileId()))schedule(c,n);}finally{pending.finish();}}public void onError(@NonNull Exception e){pending.finish();}});return;}
 long profile=i.getLongExtra("profile",0);String id=i.getStringExtra("note");if(profile<=0||id==null)return;if("snooze".equals(i.getAction())||"done".equals(i.getAction())){respond(c,profile,id,"snooze".equals(i.getAction()));return;}StudyNotesStore store=new StudyNotesStore(c);Note n=store.find(profile,id);if(n==null||n.archived||n.deleted||due(n)<=0||due(n)>System.currentTimeMillis()+1000)return;
 NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);if(nm!=null){if(Build.VERSION.SDK_INT>=26)nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Study note reminders",NotificationManager.IMPORTANCE_HIGH));Intent open=new Intent(c,StudyNoteAlarmActivity.class).setData(Uri.parse("studysaathi://note/alarm/"+profile+"/"+id)).putExtra("profile",profile).putExtra("note",id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
 PendingIntent tap=PendingIntent.getActivity(c,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
 NotificationCompat.Builder b=new NotificationCompat.Builder(c,CHANNEL).setSmallIcon(R.mipmap.ic_launcher).setContentTitle("Study Saathi • Study reminder").setContentText("Time to review your notes").setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setCategory(NotificationCompat.CATEGORY_REMINDER).setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).setContentIntent(tap).addAction(0,"Snooze "+n.snooze+" min",pending(c,n,"snooze")).addAction(0,"Done",pending(c,n,"done"));
 if("Full-screen alarm".equals(n.alarmMode)&&(Build.VERSION.SDK_INT<34||nm.canUseFullScreenIntent()))b.setFullScreenIntent(tap,true);
 try{nm.notify(id.hashCode(),b.build());}catch(SecurityException ignored){}
 }
 boolean wasSnooze=n.snoozeUntil>0;n.snoozeUntil=0;if(!wasSnooze){if("Once".equals(n.repeat))n.reminder=0;else{int days="Weekly".equals(n.repeat)?7:"Custom interval".equals(n.repeat)?Math.max(1,n.repeatDays):1;Calendar date=Calendar.getInstance();date.setTimeInMillis(n.reminder);do{date.add(Calendar.DAY_OF_YEAR,days);}while(date.getTimeInMillis()-n.before*60000L<=System.currentTimeMillis());n.reminder=date.getTimeInMillis();}}
 store.save(n);schedule(c,n);
 }
}
