package com.tridev.studysaathi.data.notes;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import androidx.core.app.NotificationCompat;
import com.tridev.studysaathi.ChapterNotesActivity;
import com.tridev.studysaathi.R;
import com.tridev.studysaathi.data.notes.StudyNotesStore.Note;

public final class StudyNoteReminder extends BroadcastReceiver {
 private static final String CHANNEL="study_note_reminders";
 private static PendingIntent pending(Context c,Note n){Intent i=new Intent(c,StudyNoteReminder.class).setData(Uri.parse("studysaathi://note/reminder/"+n.profile+"/"+n.id)).putExtra("profile",n.profile).putExtra("note",n.id);return PendingIntent.getBroadcast(c,0,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 public static void cancel(Context c,Note n){AlarmManager a=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);if(a!=null)a.cancel(pending(c,n));}
 public static void schedule(Context c,Note n){cancel(c,n);if(n.reminder-n.before*60000L<=System.currentTimeMillis()||n.deleted||n.archived)return;AlarmManager a=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);if(a!=null)a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,n.reminder-n.before*60000L,pending(c,n));}
 @Override public void onReceive(Context c,Intent i){long profile=i.getLongExtra("profile",0);String id=i.getStringExtra("note");if(profile<=0||id==null)return;StudyNotesStore store=new StudyNotesStore(c);Note note=store.find(profile,id);if(note==null||note.deleted||note.archived||note.reminder<=0||note.reminder-note.before*60000L>System.currentTimeMillis()+1000)return;
  NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);if(nm!=null){if(Build.VERSION.SDK_INT>=26)nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Study note reminders",NotificationManager.IMPORTANCE_DEFAULT));Intent open=new Intent(c,ChapterNotesActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);PendingIntent tap=PendingIntent.getActivity(c,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
   try{nm.notify(id.hashCode(),new NotificationCompat.Builder(c,CHANNEL).setSmallIcon(R.mipmap.ic_launcher).setContentTitle("Study Saathi").setContentText("Time to review your study notes").setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setAutoCancel(true).setContentIntent(tap).build());}catch(SecurityException ignored){}
  }if(!"Once".equals(note.repeat)){long step=("Weekly".equals(note.repeat)?7:1)*86400000L;note.reminder+=step;if(note.reminder<=System.currentTimeMillis())note.reminder=System.currentTimeMillis()+step;store.save(note);schedule(c,note);}else{note.reminder=0;store.save(note);}
 }
}
