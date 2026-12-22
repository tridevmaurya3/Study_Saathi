package com.tridev.studysaathi;
import android.app.Dialog;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.tridev.studysaathi.R;
import com.tridev.studysaathi.BuildConfig;
/** Debug-only four-screen rehearsal. No Firebase, network, preferences or profile writes. */
public final class LiveDirectoryRehearsal {
 private final AppCompatActivity a; private final Dialog d; private LinearLayout body;
 private LiveDirectoryRehearsal(AppCompatActivity a){this.a=a;d=new Dialog(a);d.requestWindowFeature(Window.FEATURE_NO_TITLE);}
 public static void open(AppCompatActivity a){if(!BuildConfig.DEBUG||a.isFinishing())return;LiveDirectoryRehearsal u=new LiveDirectoryRehearsal(a);u.home();u.d.show();Window w=u.d.getWindow();if(w!=null){w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);w.setLayout(-1,-1);}}
 private int dp(int n){return (int)(a.getResources().getDisplayMetrics().density*n+.5f);}
 private int color(int n){return a.getColor(n);}
 private LinearLayout col(){LinearLayout l=new LinearLayout(a);l.setOrientation(1);return l;}
 private void add(LinearLayout l,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(8);l.addView(v,p);}
 private TextView text(String s,int size,boolean bold){TextView t=new TextView(a);t.setText(s);t.setTextSize(size);t.setTextColor(color(R.color.ss_text_primary));if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
 private LinearLayout card(){LinearLayout c=col();c.setPadding(dp(12),dp(8),dp(12),dp(12));GradientDrawable g=new GradientDrawable();g.setColor(color(R.color.ss_surface));g.setCornerRadius(dp(16));g.setStroke(dp(1),color(R.color.ss_outline));c.setBackground(g);return c;}
 private void button(String s,boolean primary,Runnable fn){MaterialButton b=new MaterialButton(a);b.setText(s);b.setAllCaps(false);b.setCornerRadius(dp(14));b.setMinHeight(dp(48));b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(color(primary?R.color.ss_primary:R.color.ss_blue_soft)));b.setTextColor(color(primary?R.color.ss_on_primary:R.color.ss_primary));b.setOnClickListener(v->fn.run());add(body,b);}
 private void page(String title,String subtitle){LinearLayout root=col();root.setPadding(dp(16),dp(8),dp(16),dp(16));root.setBackgroundColor(color(R.color.ss_surface_soft));LinearLayout header=card();TextView back=text("‹   "+title,20,true);back.setOnClickListener(v->d.dismiss());add(header,back);add(header,text(subtitle,13,false));add(root,header);ScrollView scroll=new ScrollView(a);body=col();scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));add(body,text("Isolated rehearsal · Live directory disabled",13,true));d.setContentView(root);}
 private void item(String title,String subtitle){LinearLayout c=card();add(c,text(title,17,true));add(c,text(subtitle,13,false));add(body,c);}
 private void directory(){page("Smart Member Mapping","Read only · Example profiles");for(LiveDirectoryPreview.Row r:LiveDirectoryPreview.parse(LiveDirectoryPreview.fixture(),"example-family",1))item(r.name,r.role.equals("GUARDIAN")?"Guardian · Example":"Child · Not mapped");item("Directory only","No study records, real accounts or mappings changed.");button("Done",false,this::home);}
 private void home(){page("Family Verification","Family Hub integration");item("Secure directory request","Example flow only. Real QR unavailable until activation.");button("Preview approved response",true,this::review);}
 private void review(){directory();}
}
