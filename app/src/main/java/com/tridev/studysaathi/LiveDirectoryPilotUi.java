package com.tridev.studysaathi;
import android.app.Dialog;
import java.util.Map;
import java.util.List;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.tridev.studysaathi.R;
import com.tridev.studysaathi.BuildConfig;
/** Disabled-by-default live pilot UI. No data or tokens retained after close. */
final class LiveDirectoryPilotUi {
 private final AppCompatActivity a; private final Dialog d; private LinearLayout body;
 private final LiveDirectoryHttpsExchange exchange;
 private final String family;
 private final java.util.concurrent.ExecutorService worker=java.util.concurrent.Executors.newSingleThreadExecutor();
 private volatile boolean closed,stopPolling;private boolean busy;
 private volatile LiveDirectoryProtocol protocol;
 private androidx.lifecycle.LifecycleEventObserver observer;
 private final android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());
 private LiveDirectoryPilotUi(AppCompatActivity a,LiveDirectoryHttpsExchange exchange,String family){this.a=a;this.exchange=exchange;this.family=family;d=new Dialog(a);d.requestWindowFeature(Window.FEATURE_NO_TITLE);}
 static void open(AppCompatActivity a,com.google.firebase.auth.FirebaseAuth host,com.google.firebase.auth.FirebaseAuth shared){
  if(!LiveDirectoryProtocol.liveAvailable()||LiveDirectoryPilotConfig.FAMILY_ID.isEmpty()||a.isFinishing()||a.isDestroyed())return;
  try{
   LiveDirectoryPilotUi ui=new LiveDirectoryPilotUi(a,new LiveDirectoryHttpsExchange(host,shared,false),LiveDirectoryPilotConfig.FAMILY_ID);
   ui.observer=(source,event)->{if(event==androidx.lifecycle.Lifecycle.Event.ON_STOP)ui.close();};a.getLifecycle().addObserver(ui.observer);
   ui.d.setOnDismissListener(v->ui.close());ui.home();Window w=ui.d.getWindow();if(w!=null)w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);ui.d.show();if(w!=null)w.setLayout(-1,-1);ui.watchSession();
  }catch(RuntimeException e){android.widget.Toast.makeText(a,"Live directory unavailable",android.widget.Toast.LENGTH_SHORT).show();}
 }
 private void watchSession(){if(!current()){close();return;}main.postDelayed(this::watchSession,1000);}
 private boolean current(){return !closed&&!a.isFinishing()&&!a.isDestroyed()&&exchange.current();}
 private interface Work<T>{T run()throws Exception;}
 private <T> void run(Work<T> work,java.util.function.Consumer<T> success){
  if(busy||!current())return;busy=true;
  worker.execute(()->{try{T value=work.run();main.post(()->{if(!current()){close();return;}busy=false;try{success.accept(value);}catch(RuntimeException e){fail(LiveDirectoryProtocol.Reason.UI_RESPONSE);}});}catch(Exception error){main.post(()->{if(!closed){if(!current()){close();return;}busy=false;fail(LiveDirectoryProtocol.reason(error));}});}});
 }
 private void fresh(){if(protocol!=null)protocol.close();protocol=new LiveDirectoryProtocol(false,family,this::current,exchange,android.os.SystemClock::elapsedRealtime);}
 private void close(){if(closed)return;closed=true;stopPolling=true;stopScanner();main.removeCallbacksAndMessages(null);worker.shutdownNow();if(protocol!=null)protocol.close();a.getLifecycle().removeObserver(observer);d.dismiss();}
 private void fail(){fail(LiveDirectoryProtocol.Reason.REQUEST_FAILED);}
 private void fail(LiveDirectoryProtocol.Reason reason){stopPolling=true;stopScanner();if(protocol!=null)protocol.close();page("Verification result","Secure directory");item("Request unavailable","No access granted. Create a new request. ["+reason.name()+"]");button("Done",true,this::close);}
 private int dp(int n){return (int)(a.getResources().getDisplayMetrics().density*n+.5f);}
 private int color(int n){return a.getColor(n);}
 private LinearLayout col(){LinearLayout l=new LinearLayout(a);l.setOrientation(1);return l;}
 private void add(LinearLayout l,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(8);l.addView(v,p);}
 private TextView text(String s,int size,boolean bold){TextView t=new TextView(a);t.setText(s);t.setTextSize(size);t.setTextColor(color(R.color.ss_text_primary));if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
 private LinearLayout card(){LinearLayout c=col();c.setPadding(dp(12),dp(8),dp(12),dp(12));GradientDrawable g=new GradientDrawable();g.setColor(color(R.color.ss_surface));g.setCornerRadius(dp(16));g.setStroke(dp(1),color(R.color.ss_outline));c.setBackground(g);return c;}
 private void button(String s,boolean primary,Runnable fn){MaterialButton b=new MaterialButton(a);b.setText(s);b.setAllCaps(false);b.setCornerRadius(dp(14));b.setMinHeight(dp(48));b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(color(primary?R.color.ss_primary:R.color.ss_blue_soft)));b.setTextColor(color(primary?R.color.ss_on_primary:R.color.ss_primary));b.setOnClickListener(v->fn.run());add(body,b);}
 private void page(String title,String subtitle){LinearLayout root=col();root.setPadding(dp(16),dp(8),dp(16),dp(16));root.setBackgroundColor(color(R.color.ss_surface_soft));LinearLayout header=card();TextView back=text("‹   "+title,20,true);back.setOnClickListener(v->close());add(header,back);add(header,text(subtitle,13,false));add(root,header);ScrollView scroll=new ScrollView(a);body=col();scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));add(body,text("Private pilot · Read-only directory",13,true));d.setContentView(root);}
 private void item(String title,String subtitle){LinearLayout c=card();add(c,text(title,17,true));add(c,text(subtitle,13,false));add(body,c);}
 private void showRows(List<LiveDirectoryPreview.Row> rows){for(LiveDirectoryPreview.Row r:rows)item(r.name,r.role.equals("GUARDIAN")?"Guardian · Verified":"Child · Not mapped");}
 private void stopScanner(){}
 private void home(){page("Family Verification","Secure cross-device request");item("Secure directory request","Owner approval required. No study records shared.");button("Create secure request",true,()->{if(busy)return;fresh();run(()->protocol.start(),this::waiting);});}
 private void waiting(String code){page("Family Verification","Waiting for Family Hub approval");
  try{com.google.zxing.common.BitMatrix bits=new com.google.zxing.qrcode.QRCodeWriter().encode(code,com.google.zxing.BarcodeFormat.QR_CODE,320,320);android.graphics.Bitmap bmp=android.graphics.Bitmap.createBitmap(320,320,android.graphics.Bitmap.Config.ARGB_8888);int[] pixels=new int[320*320];for(int y=0;y<320;y++)for(int x=0;x<320;x++)pixels[y*320+x]=bits.get(x,y)?0xff000000:0xffffffff;bmp.setPixels(pixels,0,320,0,0,320,320);ImageView qr=new ImageView(a);qr.setImageBitmap(bmp);qr.setContentDescription("Private request QR");body.addView(qr,new LinearLayout.LayoutParams(-1,dp(210)));}catch(Exception e){fail(LiveDirectoryProtocol.Reason.START_QR);return;}
  item("Scan with Family Hub",code);TextView status=text("Waiting for owner approval",14,true);add(body,status);long deadline=android.os.SystemClock.elapsedRealtime()+protocol.remainingMillis();stopPolling=false;
  button("Cancel request",false,()->{stopPolling=true;status.setText("Cancelling…");});
  main.post(new Runnable(){public void run(){if(!current()||stopPolling||protocol.stage()!=LiveDirectoryProtocol.Stage.WAITING)return;long left=Math.max(0,(deadline-android.os.SystemClock.elapsedRealtime()+999)/1000);status.setText("Waiting for approval · "+left+"s");if(left>0)main.postDelayed(this,1000);}});
  run(()->{while(current()&&!stopPolling&&android.os.SystemClock.elapsedRealtime()<deadline){if(protocol.receive()){if(stopPolling)throw new IllegalStateException();return protocol.result();}Thread.sleep(1500);}if(protocol.stage()==LiveDirectoryProtocol.Stage.WAITING)protocol.cancelOrReject();throw new IllegalStateException();},rows->{if(stopPolling){fail();return;}page("Smart Member Mapping","Verified directory · Read only");showRows(rows);item("Directory only","No study records, permanent mapping or continuing access.");button("Done",true,this::close);});
 }
}

