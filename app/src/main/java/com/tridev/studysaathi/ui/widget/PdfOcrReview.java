package com.tridev.studysaathi.ui.widget;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions;
import com.tridev.studysaathi.R;
import com.tridev.studysaathi.data.ai.PdfQuestionEvidence;
import java.io.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Page-at-a-time PDF OCR. Only a single bounded bitmap is used by OCR at a time.
 * Text extraction on API 35+ is optional; older devices use the same raster OCR as scans.
 */
public final class PdfOcrReview {
    public interface Listener { void onAttach(PdfQuestionEvidence evidence); void onClosed(); }
    private static final long MAX_FILE = 40L*1024*1024;
    private static final int MAX_PAGE_TEXT = 6000;
    private final android.app.Activity activity;
    private final Uri uri;
    private final Listener listener;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final TreeMap<Integer,String> texts = new TreeMap<>();
    private volatile boolean closed, stop;
    private boolean busy;
    private File file;
    private String name = "PDF";
    private int total, current, firstSelected, lastSelected;
    private int previewGeneration;
    private AlertDialog dialog;
    private TextView title,status,position;
    private EditText first,last,review;
    private Spinner language;
    private Button start,all,previous,next,retry,attach,cancel;
    private ProgressBar progress;
    private ImageView preview;
    private LinearLayout pageStrip;
    private Bitmap shownBitmap;

    public PdfOcrReview(android.app.Activity activity, Uri uri, Listener listener) {
        this.activity=activity;this.uri=uri;this.listener=listener;
    }
    public void show() {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(12),dp(8),dp(12),dp(12));
        layout.setBackgroundColor(color(R.color.ss_surface_soft));
        title=label("PDF खोल रहे हैं…",16);layout.addView(title);
        LinearLayout filters = row(layout);
        first=number("पहला पेज",filters);last=number("अंतिम पेज",filters);
        language=new Spinner(activity,Spinner.MODE_DROPDOWN);
        language.setPopupBackgroundResource(R.drawable.bg_professional_dropdown_popup);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(activity,R.layout.item_professional_dropdown,
                new String[]{"Auto","संस्कृत / हिंदी","English"});
        language.setAdapter(adapter);
        filters.addView(language,new LinearLayout.LayoutParams(0,dp(48),1.4f));
        LinearLayout commands=row(layout);
        all=button("All",commands);start=button("OCR शुरू",commands);cancel=button("रोकें",commands);
        HorizontalScrollView stripScroll=new HorizontalScrollView(activity);
        pageStrip=new LinearLayout(activity);pageStrip.setOrientation(LinearLayout.HORIZONTAL);
        stripScroll.addView(pageStrip);layout.addView(stripScroll,new LinearLayout.LayoutParams(-1,dp(48)));
        status=label("PDF तैयार हो रही है…",13);layout.addView(status);
        progress=new ProgressBar(activity,null,android.R.attr.progressBarStyleHorizontal);
        layout.addView(progress,new LinearLayout.LayoutParams(-1,dp(8)));
        preview=new ImageView(activity);preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setContentDescription("Selected PDF page preview");
        layout.addView(preview,new LinearLayout.LayoutParams(-1,dp(180)));
        position=label("OCR Review (संपादित करें)",14);layout.addView(position);
        review=new EditText(activity);
        review.setTextSize(15);review.setGravity(android.view.Gravity.TOP|android.view.Gravity.START);
        review.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        review.setHint("इस पेज का डिजिटल टेक्स्ट");review.setMinLines(4);
        review.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(MAX_PAGE_TEXT)});
        layout.addView(StructuredOcrEditor.wrap(activity, review),new LinearLayout.LayoutParams(-1,-2));
        LinearLayout navigation=row(layout);
        previous=button("पिछला",navigation);next=button("अगला",navigation);
        LinearLayout footer=row(layout);
        retry=button("फिर से OCR",footer);attach=button("AI में जोड़ें",footer);
        ScrollView scroll=new ScrollView(activity);scroll.setFillViewport(true);scroll.addView(layout);
        dialog=new MaterialAlertDialogBuilder(activity).setTitle("PDF पढ़ें").setView(scroll)
                .setNegativeButton("बंद करें",null).create();
        dialog.setOnDismissListener(d->close());dialog.show();
        if(dialog.getWindow()!=null) dialog.getWindow().setLayout(-1,-1);
        all.setOnClickListener(v->{
            if(total>PdfQuestionEvidence.MAX_BATCH_PAGES) {
                status.setText("एक बार में अधिकतम "+PdfQuestionEvidence.MAX_BATCH_PAGES+" पेज चुनें।");
            } else { first.setText("1");last.setText(Integer.toString(total)); }
        });
        start.setOnClickListener(v->beginBatch());
        cancel.setOnClickListener(v->{stop=true;status.setText("मौजूदा पेज के बाद रोक रहे हैं…");cancel.setEnabled(false);});
        previous.setOnClickListener(v->navigate(texts.lowerKey(current)));
        next.setOnClickListener(v->navigate(texts.higherKey(current)));
        retry.setOnClickListener(v->{if(current>0){saveCurrent();runOcr(current,current,true);}});
        attach.setOnClickListener(v->{
            saveCurrent();
            PdfQuestionEvidence evidence=new PdfQuestionEvidence(name,texts);
            if(evidence.isEmpty()){status.setText("कोई पढ़ा हुआ टेक्स्ट उपलब्ध नहीं है।");return;}
            listener.onAttach(evidence);dialog.dismiss();
        });
        setBusy(true);
        executor.execute(this::openFile);
    }
    private int dp(int n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}
    private int color(int id){return ContextCompat.getColor(activity,id);}
    private TextView label(String value,int size){
        TextView t=new TextView(activity);t.setText(value);t.setTextSize(size);
        t.setTextColor(color(R.color.ss_text_primary));t.setPadding(dp(4),dp(5),dp(4),dp(5));return t;
    }
    private LinearLayout row(LinearLayout parent){
        LinearLayout r=new LinearLayout(activity);r.setGravity(android.view.Gravity.CENTER_VERTICAL);
        parent.addView(r,new LinearLayout.LayoutParams(-1,-2));return r;
    }
    private EditText number(String hint,LinearLayout row){
        EditText e=new EditText(activity);e.setTextSize(14);e.setSingleLine(true);
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);e.setHint(hint);
        row.addView(e,new LinearLayout.LayoutParams(0,dp(48),1));return e;
    }
    private Button button(String text,LinearLayout row){
        com.google.android.material.button.MaterialButton b=new com.google.android.material.button.MaterialButton(activity);
        b.setText(text);b.setTextSize(12);b.setAllCaps(false);b.setSingleLine(true);
        b.setMinWidth(0);b.setPadding(dp(3),0,dp(3),0);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(48),1);p.setMargins(dp(3),0,dp(3),0);
        row.addView(b,p);return b;
    }
    private void ui(Runnable action){activity.runOnUiThread(()->{if(!closed&&!activity.isFinishing()&&!activity.isDestroyed())action.run();});}
    private void openFile(){
        try{
            try(Cursor c=activity.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
                if(c!=null&&c.moveToFirst()&&!c.isNull(0))name=c.getString(0);
            }
            file=File.createTempFile("ask-pdf-", ".pdf",activity.getCacheDir());
            try(InputStream in=activity.getContentResolver().openInputStream(uri); FileOutputStream out=new FileOutputStream(file)){
                if(in==null)throw new IOException("PDF नहीं खुली।");
                byte[] buf=new byte[16384];int n;long bytes=0;
                while((n=in.read(buf))!=-1){
                    if(closed) return;
                    bytes+=n;if(bytes>MAX_FILE)throw new IOException("PDF 40 MB से छोटी चुनें।");
                    out.write(buf,0,n);
                }
            }
            try(PdfRenderer renderer=openRenderer()){total=renderer.getPageCount();}
            if(total<1)throw new IOException("PDF में कोई पेज नहीं है।");
            ui(()->{
                title.setText(name+" • "+total+" पेज");
                first.setText("1");last.setText(Integer.toString(Math.min(5,total)));
                status.setText("पेज और भाषा चुनें।");setBusy(false);
                requestPreview(1);
            });
        }catch(Exception e){ui(()->{status.setText("PDF नहीं खुली: "+error(e));setBusy(false);});}
    }
    private PdfRenderer openRenderer() throws IOException {
        ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
        try{return new PdfRenderer(fd);}catch(IOException|RuntimeException e){fd.close();throw e;}
    }
    private void beginBatch(){
        int a,b;
        try{a=Integer.parseInt(first.getText().toString());b=Integer.parseInt(last.getText().toString());}
        catch(NumberFormatException e){status.setText("सही पेज संख्या लिखें।");return;}
        if(!PdfQuestionEvidence.validRange(a,b,total)){
            status.setText("1–"+total+" के बीच अधिकतम 20 लगातार पेज चुनें।");return;
        }
        firstSelected=a;lastSelected=b;texts.clear();current=0;review.setText("");rebuildStrip();
        runOcr(a,b,false);
    }
    private void runOcr(int a,int b,boolean force){
        if(busy||file==null)return;
        final int lang=language.getSelectedItemPosition();
        stop=false;setBusy(true);progress.setMax(b-a+1);progress.setProgress(0);
        status.setText("OCR जारी • 0/"+(b-a+1)+" पेज");
        executor.execute(()->{
            Map<Integer,String> processed=new LinkedHashMap<>();
            int failures=0;
            try(PdfRenderer renderer=openRenderer()){
                for(int i=a;i<=b&&!closed&&!stop;i++){
                    String text="";
                    try(PdfRenderer.Page page=renderer.openPage(i-1)){
                        if(!force&&Build.VERSION.SDK_INT>=35)text=embeddedText(page);
                        if(force||text.trim().length()<20){
                            Bitmap bitmap=render(page,1900);
                            try{text=recognize(bitmap,lang);}finally{bitmap.recycle();}
                        }
                    }catch(Exception e){text="";}
                    if(!text.trim().isEmpty())processed.put(i,limit(com.tridev.studysaathi.data.content.structured.StructuredOcr.upgradeStoredText(text.trim())));
                    else failures++;
                    final int done=i-a+1;
                    ui(()->{progress.setProgress(done);status.setText("OCR जारी • "+done+"/"+(b-a+1)+" पेज");});
                }
            }catch(Exception e){failures++;}
            final int failed=failures; final boolean stopped=stop;
            ui(()->{
                texts.putAll(processed);
                if(!force&&current==0) {
                    current=texts.isEmpty()?a:texts.firstKey();
                    if(!texts.containsKey(current))texts.put(current,"");
                }
                if(current>0&&texts.containsKey(current))loadCurrent();
                setBusy(false);rebuildStrip();
                status.setText((stopped?"रोका गया • ":"")+processed.size()+"/"+(b-a+1)+" पेज पढ़े गए"
                        +(failed>0?" • "+failed+" नहीं पढ़े गए":""));
            });
        });
    }
    @androidx.annotation.RequiresApi(35)
    private static String embeddedText(PdfRenderer.Page page){
        try{
            StringBuilder out=new StringBuilder();
            for(android.graphics.pdf.content.PdfPageTextContent part:page.getTextContents()){
                out.append(part.getText()).append('\n');if(out.length()>=MAX_PAGE_TEXT)break;
            }
            return limit(out.toString());
        }catch(RuntimeException e){return "";}
    }
    private static String limit(String s){
        int end=Math.min(s.length(),MAX_PAGE_TEXT);
        if(end<s.length()&&end>0&&Character.isHighSurrogate(s.charAt(end-1)))end--;
        return s.substring(0,end);
    }
    private static Bitmap render(PdfRenderer.Page page,int max){
        float scale=Math.min((float)max/Math.max(1,page.getWidth()),(float)max/Math.max(1,page.getHeight()));
        Bitmap image=Bitmap.createBitmap(Math.max(1,Math.round(page.getWidth()*scale)),
                Math.max(1,Math.round(page.getHeight()*scale)),Bitmap.Config.ARGB_8888);
        image.eraseColor(Color.WHITE);
        try{page.render(image,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);return image;}
        catch(RuntimeException e){image.recycle();throw e;}
    }
    private static String recognize(Bitmap image,int language) throws Exception{
        if (language == 0) return com.tridev.studysaathi.data.content.scanner.StructuredPageRecognizer.recognize(image);
        InputImage input=InputImage.fromBitmap(image,0);
        String latin="",dev="";
        if(language!=1){
            TextRecognizer recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            try{latin=com.tridev.studysaathi.data.content.scanner.StructuredPageRecognizer.format(Tasks.await(recognizer.process(input)),null); }
            catch(Exception error){if(language==2)throw error;}finally{recognizer.close();}
        }
        if(language!=2){
            TextRecognizer recognizer=TextRecognition.getClient(new DevanagariTextRecognizerOptions.Builder().build());
            try{dev=com.tridev.studysaathi.data.content.scanner.StructuredPageRecognizer.format(null,Tasks.await(recognizer.process(input))); }
            catch(Exception error){if(language==1)throw error;}finally{recognizer.close();}
        }
        if(language==1)return dev;
        if(language==2)return latin;
        long devanagari=dev.codePoints().filter(c->c>=0x0900&&c<=0x097f).count();
        return devanagari>=3||latin.trim().isEmpty()?dev:latin;
    }
    private void saveCurrent(){if(current>0&&texts.containsKey(current))texts.put(current,review.getText().toString());}
    private void navigate(Integer target){if(target==null||busy)return; saveCurrent();current=target;loadCurrent();rebuildStrip();}
    private void loadCurrent(){
        review.setText(texts.get(current));position.setText("OCR Review • पेज "+current);
        requestPreview(current);
        updateButtons();
    }
    private void rebuildStrip(){
        pageStrip.removeAllViews();
        if(firstSelected<=0)return;
        for(int i=firstSelected;i<=lastSelected;i++){
            final int page=i;
            Button chip=new Button(activity);chip.setText(Integer.toString(i)+(texts.containsKey(i)&&!texts.get(i).trim().isEmpty()?" ✓":""));
            chip.setTextSize(12);chip.setMinWidth(0);chip.setEnabled(!busy);
            chip.setContentDescription("PDF page "+i);
            pageStrip.addView(chip,new LinearLayout.LayoutParams(dp(54),dp(44)));
            chip.setOnClickListener(v->{
                saveCurrent();
                if(!texts.containsKey(page))texts.put(page,"");
                current=page;loadCurrent();rebuildStrip();
            });
        }
    }
    private void requestPreview(int pageNumber){
        final int generation=++previewGeneration;
        executor.execute(()->{
            try(PdfRenderer renderer=openRenderer();PdfRenderer.Page page=renderer.openPage(pageNumber-1)){
                Bitmap image=render(page,700);
                activity.runOnUiThread(()->{
                    if(closed||generation!=previewGeneration||activity.isDestroyed()){image.recycle();return;}
                    preview.setImageBitmap(image);if(shownBitmap!=null)shownBitmap.recycle();shownBitmap=image;
                });
            }catch(Exception ignored){}
        });
    }
    private void setBusy(boolean value){busy=value;updateButtons();}
    private void updateButtons(){
        boolean ready=total>0&&!busy;
        first.setEnabled(ready);last.setEnabled(ready);language.setEnabled(ready);
        all.setEnabled(ready);start.setEnabled(ready);cancel.setEnabled(busy&&total>0&&!stop);
        review.setEnabled(ready&&current>0);retry.setEnabled(ready&&current>0);
        previous.setEnabled(ready&&texts.lowerKey(current)!=null);
        next.setEnabled(ready&&texts.higherKey(current)!=null);
        attach.setEnabled(ready&&!texts.isEmpty());
        for(int i=0;i<pageStrip.getChildCount();i++)pageStrip.getChildAt(i).setEnabled(ready);
    }
    private static String error(Exception e){return e.getMessage()==null?"PDF unreadable":e.getMessage();}
    public void dismiss(){if(dialog!=null&&dialog.isShowing())dialog.dismiss();else close();}
    private void close(){
        if(closed)return;closed=true;stop=true;++previewGeneration;
        if(shownBitmap!=null){preview.setImageDrawable(null);shownBitmap.recycle();shownBitmap=null;}
        executor.execute(()->{if(file!=null)file.delete();});executor.shutdown();
        listener.onClosed();
    }
}

