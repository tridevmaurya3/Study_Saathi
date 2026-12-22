package com.tridev.studysaathi;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.qrcode.QRCodeWriter;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import com.tridev.studysaathi.R;

public final class PrivateReleaseTransportUi {
    private final AppCompatActivity activity;
    private final BooleanSupplier current;
    private final PrivateReleaseClient client;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ExecutorService cancellation=Executors.newSingleThreadExecutor();
    private Dialog dialog;
    private LinearLayout body;
    private String code="",receiver="",receipt="";
    private volatile long deadline;
    private volatile boolean closed;
    private boolean inFlight;
    private volatile int epoch;
    
    public PrivateReleaseTransportUi(AppCompatActivity a,BooleanSupplier current,com.google.firebase.auth.FirebaseAuth host,com.google.firebase.auth.FirebaseAuth shared){activity=a;this.current=current;client=new PrivateReleaseClient(host,shared,false);}
    private int dp(int v){return (int)(activity.getResources().getDisplayMetrics().density*v+.5f);}
    private int color(int id){return activity.getColor(id);}
    private GradientDrawable shape(int fill){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(16));d.setStroke(dp(1),color(R.color.ss_outline));return d;}
    private LinearLayout col(){LinearLayout l=new LinearLayout(activity);l.setOrientation(1);return l;}
    private TextView label(String t,int size,boolean bold){TextView v=new TextView(activity);v.setText(t);v.setTextSize(size);v.setTextColor(color(R.color.ss_text_primary));if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;}
    private void add(LinearLayout p,View v,int gap){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(gap);p.addView(v,lp);}
    private LinearLayout card(){LinearLayout l=col();l.setPadding(dp(12),dp(12),dp(12),dp(12));l.setBackground(shape(color(R.color.ss_surface)));return l;}
    private MaterialButton button(String title,boolean primary,Runnable fn){MaterialButton v=new MaterialButton(activity);v.setText(title);v.setAllCaps(false);v.setMinHeight(dp(48));v.setCornerRadius(dp(14));v.setBackgroundTintList(android.content.res.ColorStateList.valueOf(color(primary?R.color.ss_primary:R.color.ss_blue_soft)));v.setTextColor(color(primary?R.color.ss_on_primary:R.color.ss_primary));v.setOnClickListener(w->{if(alive())fn.run();});return v;}
    private boolean alive(){if(closed)return false;if(!current.getAsBoolean()||!client.current()){close();return false;}return true;}
    public void show(){if(!alive())return;dialog=new Dialog(activity);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);dialog.setOnDismissListener(d->close());home();dialog.show();Window w=dialog.getWindow();if(w!=null){w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(color(R.color.ss_surface_soft)));w.setLayout(-1,-1);}}
    private void page(String title,String subtitle,Runnable back){if(!alive()||dialog==null)return;
        LinearLayout root=col();root.setBackgroundColor(color(R.color.ss_surface_soft));root.setPadding(dp(12),dp(12),dp(12),dp(12));LinearLayout h=card();LinearLayout row=new LinearLayout(activity);row.setGravity(Gravity.CENTER_VERTICAL);
        MaterialButton arrow=button("‹",false,back);arrow.setContentDescription("Back");row.addView(arrow,new LinearLayout.LayoutParams(dp(52),dp(48)));
        LinearLayout names=col();names.setPadding(dp(10),0,0,0);add(names,label(title,19,true),0);add(names,label(subtitle,12,false),3);row.addView(names,new LinearLayout.LayoutParams(0,-2,1));add(h,row,0);add(root,h,0);
        ScrollView scroll=new ScrollView(activity);body=col();scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        TextView note=label("Private Release test · synthetic directory only",13,true);note.setTextColor(color(R.color.ss_primary));add(body,note,8);dialog.setContentView(root);
    }
    private EditText input(String hint,boolean password){EditText v=new EditText(activity);v.setSingleLine(true);v.setSaveEnabled(false);v.setHint(hint);v.setTextColor(color(R.color.ss_text_primary));v.setHintTextColor(color(R.color.ss_text_primary));v.setPadding(dp(12),dp(8),dp(12),dp(8));v.setBackground(shape(color(R.color.ss_surface)));v.setInputType(android.text.InputType.TYPE_CLASS_TEXT|(password?android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD:android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));return v;}
    interface Answer {void accept(JSONObject value)throws Exception;}
    private void call(String route,JSONObject args,TextView status,Answer answer){
        if(inFlight)return;inFlight=true;int active=epoch;
        worker.execute(()->{JSONObject value=null;Exception failure=null;try{value=client.call(route,args);}catch(Exception e){failure=e;}
            JSONObject output=value;Exception problem=failure;activity.runOnUiThread(()->{if(!alive()||epoch!=active)return;inFlight=false;if(problem!=null){status.setText(PrivateReleaseDiagnostics.message(problem));return;}try{if(output==null)throw new IllegalStateException();answer.accept(output);}catch(Exception e){status.setText(PrivateReleaseDiagnostics.message(e));}});});
    }
    private void fail(TextView status){status.setText("Invalid verification code.");}
    private void cancelPending(){String c=code,r=receiver;code="";receiver="";receipt="";deadline=0;epoch++;inFlight=false;
        if(PrivateReleaseClient.valid(c)&&PrivateReleaseClient.valid(r))cancellation.execute(()->{try{client.call("cancel",PrivateReleaseClient.args("code",c,"receiver",r));}catch(Exception ignored){}});
    }
    public void close(){if(closed)return;closed=true; cancelPending();worker.shutdownNow();cancellation.shutdown();if(dialog!=null){Dialog d=dialog;dialog=null;d.dismiss();}}
    private void home(){if(!alive())return;cancelPending();page("Family Verification","Verified account · private HTTPS test",this::close);LinearLayout c=card();add(c,label("Create a private two-minute request and approve it in Family Hub. Synthetic directory only.",15,false),0);TextView status=label("",13,true);add(c,status,6);MaterialButton create=button("Create secure request",true,()->{status.setText("Creating request…");try{call("start",PrivateReleaseClient.args(),status,r->{String k=r.getString("code"),rec=r.getString("receiver");if(!PrivateReleaseClient.valid(k)||!PrivateReleaseClient.valid(rec))throw new JSONException("Invalid response");code=k;receiver=rec;long remaining=Math.min(120000L,Math.max(0L,r.getLong("expires")-System.currentTimeMillis()));deadline=SystemClock.elapsedRealtime()+remaining;waiting();});}catch(Exception e){fail(status);}});add(c,create,8);add(body,c,8);}
        private void waiting(){
        page("Family Verification","Waiting for Family Hub approval",this::home);
        LinearLayout c=card();add(c,label("Private verification request",16,true),0);
        try{com.google.zxing.common.BitMatrix bits=new QRCodeWriter().encode(code,BarcodeFormat.QR_CODE,480,480);Bitmap bmp=Bitmap.createBitmap(480,480,Bitmap.Config.ARGB_8888);int[] pixels=new int[480*480];for(int y=0;y<480;y++)for(int x=0;x<480;x++)pixels[y*480+x]=bits.get(x,y)?Color.BLACK:Color.WHITE;bmp.setPixels(pixels,0,480,0,0,480,480);ImageView qr=new ImageView(activity);qr.setImageBitmap(bmp);qr.setContentDescription("Verification QR containing only request code");c.addView(qr,new LinearLayout.LayoutParams(-1,dp(210)));}catch(Exception ignored){}
        TextView value=label(code,17,true);value.setTextIsSelectable(false);add(c,value,8);TextView status=label("Waiting for approval…",13,true);add(c,status,6);add(body,c,8);add(body,button("Cancel request",false,this::home),10);
        int generation=epoch;String k=code,r=receiver;
        status.post(new Runnable(){public void run(){if(!alive()||generation!=epoch)return;long left=Math.max(0,(deadline-SystemClock.elapsedRealtime()+999)/1000);status.setText("Waiting for approval · "+(left/60)+":"+String.format(java.util.Locale.ROOT,"%02d",left%60));if(left>0)status.postDelayed(this,1000);else{cancelPending();status.setText("Request expired. Create a new request.");}}});
        worker.execute(()->{
            JSONObject received=null;Exception pollingFailure=null;
            while(!closed&&generation==epoch&&SystemClock.elapsedRealtime()<deadline&&!Thread.currentThread().isInterrupted()){
                try{JSONObject response=client.call("receive",PrivateReleaseClient.args("code",k,"receiver",r));if(!Boolean.TRUE.equals(response.opt("pending"))){received=response;break;}Thread.sleep(4000);}catch(Exception e){pollingFailure=e;break;}
            }
            JSONObject result=received;Exception problem=pollingFailure;activity.runOnUiThread(()->{if(!alive()||generation!=epoch)return;if(result==null||SystemClock.elapsedRealtime()>=deadline){cancelPending();status.setText(PrivateReleaseDiagnostics.message(problem!=null?problem:new PrivateReleaseDiagnostics.Failure("EXPIRED")));return;}try{List<String[]> rows=PrivateReleaseClient.rows(result.getJSONObject("preview"));code="";receiver="";deadline=0;epoch++;inFlight=false;directory(rows);}catch(Exception e){cancelPending();status.setText("Invalid read-only response. No access granted.");}});
        });
    }
    private void directory(List<String[]> rows){
        page("Smart Member Mapping","Verified synthetic directory · Read only",this::home);
        for(String role:new String[]{"GUARDIAN","CHILD"}){add(body,label(role.equals("GUARDIAN")?"Guardian group":"Student group",16,true),12);for(String[] row:rows)if(row[0].equals(role)){LinearLayout c=card();add(c,label(row[1],16,true),0);add(c,label(role.equals("GUARDIAN")?"Synthetic guardian":"Not mapped · Review only",13,false),5);if(role.equals("CHILD"))add(c,button("Review mapping preview",false,()->{page(row[1],"Read-only preview",()->directory(rows));LinearLayout info=card();add(info,label("No real student profile or mapping saved.",14,false),0);add(body,info,8);}),7);add(body,c,8);}}
        add(body,label("No real data, permissions or permanent mapping saved.",13,false),10);add(body,button("Refresh verification",false,this::home),8);
    }

}

