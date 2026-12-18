package com.tridev.studysaathi;
import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.tridev.studysaathi.data.notes.*;
import com.tridev.studysaathi.data.notes.StudyNotesStore.Note;
public class StudyNoteAlarmActivity extends AppCompatActivity {
 @Override protected void onCreate(Bundle b){super.onCreate(b);if(Build.VERSION.SDK_INT>=27){setShowWhenLocked(true);setTurnScreenOn(true);}else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED|WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
 long p=getIntent().getLongExtra("profile",0);String id=getIntent().getStringExtra("note");Note n=new StudyNotesStore(this).find(p,id);if(n==null||n.archived){finish();return;}LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setGravity(Gravity.CENTER);l.setPadding(32,32,32,32);l.setBackgroundColor(getColor(R.color.ss_blue_soft));TextView title=new TextView(this);title.setText("Study reminder");title.setTextSize(28);title.setTextColor(getColor(R.color.ss_primary));title.setGravity(Gravity.CENTER);l.addView(title);TextView detail=new TextView(this);detail.setText("Time to review your study notes");detail.setTextSize(16);detail.setPadding(0,16,0,24);l.addView(detail);MaterialButton snooze=new MaterialButton(this);snooze.setText("Snooze "+n.snooze+" min");snooze.setOnClickListener(v->{StudyNoteReminder.respond(this,p,id,true);finish();});l.addView(snooze,new LinearLayout.LayoutParams(-1,-2));MaterialButton done=new MaterialButton(this);done.setText("Done");done.setOnClickListener(v->{StudyNoteReminder.respond(this,p,id,false);finish();});l.addView(done,new LinearLayout.LayoutParams(-1,-2));setContentView(l);}
}
