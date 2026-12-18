package com.tridev.studysaathi;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.*;
import com.tridev.studysaathi.ui.ProfileIdentity;
import com.tridev.studysaathi.data.repository.StudentProfileRepository;
import com.tridev.studysaathi.data.local.entity.StudentProfileEntity;
import com.tridev.studysaathi.data.notes.*;
import com.tridev.studysaathi.data.notes.StudyNotesStore.Note;
import java.util.*;

public class SharedStudyNotesActivity extends AppCompatActivity {
 private final List<StudentProfileEntity> profiles=new ArrayList<>();private StudentProfileEntity selected;private LinearLayout body;private boolean syncing;
 private boolean verified(){FirebaseUser u=FirebaseAuth.getInstance().getCurrentUser();return u!=null&&u.isEmailVerified()&&ProfileIdentity.isVerifiedParent(u.getUid());}
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private TextView label(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(getColor(color));t.setPadding(dp(8),dp(5),dp(8),dp(5));return t;}
 private void add(View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(5);body.addView(v,p);}
 private void button(String s,Runnable r){MaterialButton b=new MaterialButton(this);b.setText(s);b.setOnClickListener(v->r.run());add(b);}
 @Override protected void onCreate(Bundle b){super.onCreate(b);if(!verified()){finish();return;}new StudentProfileRepository(this).getAllProfiles(new StudentProfileRepository.ProfilesCallback(){public void onSuccess(@NonNull List<StudentProfileEntity> p){if(!verified()||isFinishing())return;profiles.addAll(p);if(!p.isEmpty())selected=p.get(0);render();}public void onError(@NonNull Exception e){if(!isFinishing())render();}});render();}
 @Override protected void onResume(){super.onResume();if(!verified()){finish();return;}if(body!=null)render();}
 private void render(){if(!verified()){finish();return;}ScrollView scroll=new ScrollView(this);body=new LinearLayout(this);body.setOrientation(1);body.setPadding(dp(12),dp(12),dp(12),dp(12));body.setBackgroundColor(getColor(R.color.ss_blue_soft));scroll.addView(body);setContentView(scroll);TextView h=label("‹   Shared Study Notes",22,R.color.ss_text_primary);h.setOnClickListener(v->finish());add(h);add(label("Parent access • student-shared notes only",13,R.color.ss_text_secondary));button(selected==null?"Select student":selected.getStudentName()+"  ▾",this::choose);button(syncing?"Syncing…":"Encrypted Notes Sync",()->{if(!syncing)sync();});if(selected==null)return;int count=0;for(Note n:new StudyNotesStore(this).list(selected.getProfileId())){if(!n.shared||n.archived)continue;count++;LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(7),dp(7),dp(7),dp(7));GradientDrawable bg=new GradientDrawable();bg.setColor(getColor(R.color.ss_surface));bg.setCornerRadius(dp(14));bg.setStroke(dp(1),getColor(R.color.ss_outline));card.setBackground(bg);card.addView(label(n.subject+" • "+n.chapter,12,R.color.ss_primary));card.addView(label(n.title,18,R.color.ss_text_primary));TextView text=label(n.content,15,R.color.ss_text_primary);text.setTextIsSelectable(true);card.addView(text);add(card);}if(count==0)add(label("No notes shared by this student yet.",14,R.color.ss_text_secondary));}
 private void choose(){if(!verified()||syncing||profiles.isEmpty())return;LinearLayout box=new LinearLayout(this);box.setOrientation(1);androidx.appcompat.app.AlertDialog d=new MaterialAlertDialogBuilder(this).setTitle("Select student").setView(box).setNegativeButton("Cancel",null).create();for(StudentProfileEntity p:profiles){TextView row=label(p.getStudentName(),16,R.color.ss_primary);box.addView(row);row.setOnClickListener(v->{d.dismiss();selected=p;render();});}d.show();}
 private void sync(){if(!verified()||selected==null)return;EditText pass=new EditText(this);pass.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);pass.setHint("Sync passphrase (8+ characters)");new MaterialAlertDialogBuilder(this).setTitle("Encrypted Notes Sync").setMessage("Use the same passphrase and restored student profile on both devices. Notes are merged without deleting previous notes. Original attached files require their own backup.").setView(pass).setNegativeButton("Cancel",null).setPositiveButton("Sync",(d,w)->{if(!verified())return;char[] secret=new char[pass.length()];pass.getText().getChars(0,pass.length(),secret,0);pass.setText("");syncing=true;render();StudyNotesCloud.sync(this,selected,secret,new StudyNotesCloud.Callback(){public void done(int n){syncing=false;if(!isFinishing()&&verified()){Toast.makeText(SharedStudyNotesActivity.this,"Merged "+n+" notes",Toast.LENGTH_SHORT).show();render();}}public void failed(String s){syncing=false;if(!isFinishing()&&verified()){Toast.makeText(SharedStudyNotesActivity.this,s,Toast.LENGTH_LONG).show();render();}}});}).show();}
}
