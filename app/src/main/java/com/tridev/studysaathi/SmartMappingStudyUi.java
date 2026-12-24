package com.tridev.studysaathi;
import android.app.Dialog;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.*;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.tridev.studysaathi.family.*;
import com.tridev.studysaathi.ui.ProfileIdentity;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Explicit local student selection, consent, request code and live sync status. */
final class SmartMappingStudyUi {
    private final AppCompatActivity a;private final Dialog dialog;private final LinearLayout body;
    private final ExecutorService executor=Executors.newSingleThreadExecutor();
    private final android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());
    private final FirebaseApp app;private final SmartMappingTransport t;private boolean busy;private volatile boolean closed;
    private LifecycleEventObserver observer;
    private SmartMappingStudyUi(AppCompatActivity a){
        this.a=a;
        if(!ProfileIdentity.isParentMode())throw new IllegalStateException();
        app=SmartMappingTransport.ENABLED?DigitalStudyIntegrationSession.open(a):null;
        t=app==null?null:new SmartMappingTransport(FirebaseAuth.getInstance(),FirebaseAuth.getInstance(app),false);
        dialog=new Dialog(a);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root=new LinearLayout(a);root.setOrientation(1);root.setPadding(dp(16),dp(12),dp(16),dp(12));root.setBackgroundColor(a.getColor(R.color.ss_surface_soft));
        ScrollView scroll=new ScrollView(a);body=new LinearLayout(a);body.setOrientation(1);scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        MaterialButton close=new MaterialButton(a);close.setText("Close");close.setAllCaps(false);close.setOnClickListener(v->close());root.addView(close);dialog.setContentView(root);
        dialog.setOnDismissListener(d->close());observer=(s,e)->{if(e==Lifecycle.Event.ON_STOP)close();};a.getLifecycle().addObserver(observer);
        dialog.show();Window w=dialog.getWindow();if(w!=null){w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);w.setLayout(-1,-1);}
        if(t==null){page("Smart Member Mapping");text("Mapping activation is disabled. No study data will be sent.",false);}else{home();watch();}
    }
    static void open(AppCompatActivity a){try{new SmartMappingStudyUi(a);}catch(RuntimeException e){Toast.makeText(a,"Mapping unavailable",Toast.LENGTH_SHORT).show();}}
    private int dp(int n){return (int)(n*a.getResources().getDisplayMetrics().density+.5f);}
    private boolean current(){return !closed&&t!=null&&t.current()&&ProfileIdentity.isParentMode()&&!a.isFinishing()&&!a.isDestroyed();}
    private void close(){if(closed)return;closed=true;main.removeCallbacksAndMessages(null);executor.shutdownNow();a.getLifecycle().removeObserver(observer);dialog.dismiss();}
    private void watch(){if(!current()){close();return;}main.postDelayed(this::watch,1000);}
    private void page(String title){body.removeAllViews();text(title,true);}
    private void text(String value,boolean heading){TextView v=new TextView(a);v.setText(value);v.setTextColor(a.getColor(R.color.ss_text_primary));v.setTextSize(heading?20:14);v.setPadding(dp(5),dp(7),dp(5),dp(7));if(heading)v.setTypeface(null,android.graphics.Typeface.BOLD);body.addView(v);}
    private void button(String label,Runnable action){MaterialButton b=new MaterialButton(a);b.setText(label);b.setAllCaps(false);b.setCornerRadius(dp(13));b.setOnClickListener(v->{if(!busy&&!closed)action.run();});body.addView(b,new LinearLayout.LayoutParams(-1,-2));}
    private interface Work<T>{T run()throws Exception;}
    private <T> void run(Work<T> work,Consumer<T> result){
        if(busy||!current())return;busy=true;
        executor.execute(()->{try{T x=work.run();main.post(()->{if(closed)return;busy=false;if(!current()){close();return;}try{result.accept(x);}catch(RuntimeException e){error();}});}catch(Exception e){main.post(()->{if(!closed){busy=false;error();}});}});
    }
    private void error(){page("Mapping unavailable");text("No new access granted. Check the Family Hub approval and retry.",false);button("Back",this::home);}
    private void home(){page("Smart Member Mapping");text("Choose an existing student. Mapping never creates or modifies student records.",false);
        button("Select student",()->run(()->SmartMappingLocalSource.students(a),this::students));}
    private void students(List<SmartMappingLocalSource.Student> list){
        page("Select existing student");if(list.isEmpty())text("No active student profiles.",false);
        for(SmartMappingLocalSource.Student s:list)button(s.label(),()->selected(s));button("Back",this::home);
    }
    private void selected(SmartMappingLocalSource.Student s){
        page("Student mapping");text(s.label(),true);
        EditText input=new EditText(a);input.setHint("Family Hub offer code");input.setSingleLine(true);input.setSaveEnabled(false);body.addView(input);
        button("Check Family Hub offer",()->{String c=input.getText().toString().trim();if(!c.matches("[a-f0-9]{32}")){error();return;}run(()->t.post("inspect",SmartMappingTransport.object("code",c)),r->consent(s,c,r));});
        button("Automatic sync dashboard",()->status(s));
        button("Pause automatic sync on this device",()->run(()->{String student=SmartMappingLocalSource.known(a,app,t.sharedUid(),s.id,s.created);
            if(student!=null)SmartMappingSyncWorker.stop(a,t,student);return true;
        },ok->{page("Automatic sync paused");text("No new scheduled sync will run from this device.",false);button("Back",()->selected(s));}));
        button("Back",this::home);
    }
    private void consent(SmartMappingLocalSource.Student s,String code,JSONObject offer){
        String child=offer.optString("childName");if(child.isEmpty()){error();return;}
        page("Review mapping");text("Family child: "+child,true);text("Local student: "+s.label(),false);text("The selected student name is shown to the owner for this one-time approval.",false);
        CheckBox profile=new CheckBox(a);profile.setText("Share student name, class and board");body.addView(profile);
        CheckBox progress=new CheckBox(a);progress.setText("Share aggregate lesson completion");body.addView(progress);
        CheckBox confirm=new CheckBox(a);confirm.setText("I approve this exact mapping and selected sharing scopes");body.addView(confirm);
        button("Create approval request",()->{
            if(!confirm.isChecked()||(!profile.isChecked()&&!progress.isChecked()))return;
            List<String> scopes=new ArrayList<>();if(profile.isChecked())scopes.add("profile");if(progress.isChecked())scopes.add("progress");
            run(()->{if(!current())throw new IllegalStateException();String student=SmartMappingLocalSource.prepareStudent(a,app,t,s);
                String link=SmartMappingLocalSource.prepareLink(app,t,student,scopes);
                if(!current())throw new IllegalStateException();
                return t.post("accept",new JSONObject().put("code",code).put("student",student).put("link",link).put("studentLabel",s.name).put("scopes",new JSONArray(scopes)).put("consent",true));
            },r->{page("Waiting for owner approval");text("Enter this one-time code in Family Hub within two minutes.",false);text(r.optString("code"),true);button("Verify approved mapping",()->status(s));button("Back",()->selected(s));});
        });button("Back",()->selected(s));
    }
    private void status(SmartMappingLocalSource.Student s){
        run(()->{String student=SmartMappingLocalSource.known(a,app,t.sharedUid(),s.id,s.created);
            if(student==null)return new JSONObject().put("mapped",false);
            JSONObject r=t.post("source-status",SmartMappingTransport.object("student",student));
            return r.put("localStudent",student);
        },r->dashboard(s,r));
    }
    private void dashboard(SmartMappingLocalSource.Student s,JSONObject r){
        page("Automatic sync dashboard");text(s.label(),true);
        if(!r.optBoolean("mapped",false)){text("Not mapped / waiting for owner approval",false);}
        else{
            String student=r.optString("localStudent");long generation=r.optLong("generation");
            if(!student.matches("[a-f0-9]{32}")||generation<=0){error();return;}
            text("Mapping verified",false);text("Approved scopes: "+r.optJSONArray("scopes"),false);
            long time=r.optLong("updatedAt");text(time>0?"Last successful sync: "+java.text.DateFormat.getDateTimeInstance().format(new Date(time)):"No summary synced yet",false);
            boolean enabled=SmartMappingSyncWorker.enabled(a,t,student,generation,s.id,s.created);
            text(enabled?"Automatic sync enabled on this device":"Automatic sync paused on this device",false);
            button(enabled?"Pause automatic sync":"Enable automatic sync",()->{
                if(enabled){SmartMappingSyncWorker.stop(a,t,student);status(s);}else run(()->{
                    // Refresh generation and account before enrolling this fixed source.
                    JSONObject fresh=t.post("source-status",SmartMappingTransport.object("student",student));
                    if(!fresh.optBoolean("mapped")||fresh.getLong("generation")!=generation||!current())throw new IllegalStateException();
                    SmartMappingSyncWorker.schedule(a,t,student,generation,s.id,s.created);return true;
                },ok->status(s));
            });
        }
        button("Refresh",()->status(s));button("Back",()->selected(s));
    }
}
