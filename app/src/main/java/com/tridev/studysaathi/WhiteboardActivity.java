package com.tridev.studysaathi;

import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.snackbar.Snackbar;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.digitalink.recognition.*;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import com.tridev.studysaathi.data.ai.FirebaseStudyTutorClient;
import com.tridev.studysaathi.data.ai.SmartTutorAnswerResult;
import com.tridev.studysaathi.data.learning.WhiteboardMathEvaluator;
import com.tridev.studysaathi.data.learning.WhiteboardRecognitionPolicy;
import com.tridev.studysaathi.data.local.entity.StudentProfileEntity;
import com.tridev.studysaathi.data.repository.StudentProfileRepository;
import com.tridev.studysaathi.databinding.ActivityWhiteboardBinding;
import com.tridev.studysaathi.view.StudyWhiteboardView;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.OutputStream;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Offline-first whiteboard with explicit review of unverified handwriting. */
public final class WhiteboardActivity extends AppCompatActivity {
    private static final int BLUE=0xff2457c5, INK=0xff1f3660, MUTED=0xff566273;
    private static final int[] SOFT={0xffe5eeff,0xfffbeaf0,0xffe8f7ef,0xfffff1db,0xffede9fa,0xffe7f4f7};
    private static final String[] LANGS={"English","Hindi","Sanskrit"};
    private static final String[] TAGS={"en-US","hi","sa-Deva-IN"};
    private final Handler handler=new Handler(Looper.getMainLooper());
    private ActivityWhiteboardBinding binding;
    private TextRecognizer latin,devanagari;
    private DigitalInkRecognizer digital;
    private boolean modelReady, auto=true, running, queued, started, restoring, profileLoaded;
    private int language, penColor=INK, width=4, generation;
    private long deadline;
    private StudentProfileEntity profile;
    private SharedPreferences prefs;
    private JSONArray savedResults=new JSONArray();
    private JSONObject current;
    private String lastQuestion="";
    private Bitmap lastImage;
    private BottomSheetDialog reviewSheet;
    private FirebaseStudyTutorClient tutor;
    private final Runnable countdown=new Runnable(){
        @Override public void run(){
            if(!started||!auto||binding.studyWhiteboard.isDrawing()||binding.studyWhiteboard.isBlank())return;
            long remaining=deadline-SystemClock.uptimeMillis();
            if(remaining<=0){binding.countdown.setVisibility(View.GONE);recognize(false);return;}
            binding.countdown.setText(((remaining+999)/1000)+"s");
            binding.countdown.setVisibility(View.VISIBLE);
            handler.postDelayed(this,Math.min(remaining,200));
        }
    };
    private final ActivityResultLauncher<String> exportBoard=registerForActivityResult(
            new ActivityResultContracts.CreateDocument("image/png"),uri->{
                if(uri==null)return;
                Bitmap image=binding.studyWhiteboard.isBlank() && current!=null
                        ? createResultBitmap() : binding.studyWhiteboard.createBitmap(true);
                new Thread(()->{
                    boolean ok=false;
                    try(OutputStream out=getContentResolver().openOutputStream(uri)){
                        ok=out!=null&&image.compress(Bitmap.CompressFormat.PNG,100,out);
                    }catch(Exception ignored){}finally{image.recycle();}
                    final boolean success=ok;
                    runOnUiThread(()->{if(alive())message(success?"Whiteboard saved":"Could not save whiteboard");});
                },"whiteboard-export").start();
            });
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);binding=ActivityWhiteboardBinding.inflate(getLayoutInflater());setContentView(binding.getRoot());
        latin=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        devanagari=TextRecognition.getClient(new DevanagariTextRecognizerOptions.Builder().build());
        tutor=new FirebaseStudyTutorClient(this);
        binding.buttonBack.setOnClickListener(v->getOnBackPressedDispatcher().onBackPressed());
        binding.buttonPen.setOnClickListener(v->select(StudyWhiteboardView.Tool.PEN));
        binding.buttonEraser.setOnClickListener(v->select(StudyWhiteboardView.Tool.ERASER));
        binding.buttonShapes.setOnClickListener(v->showTools(true));
        binding.buttonBoardTools.setOnClickListener(v->showTools(false));
        binding.buttonUndo.setOnClickListener(v->binding.studyWhiteboard.undo());
        binding.buttonRedo.setOnClickListener(v->binding.studyWhiteboard.redo());
        binding.buttonPenSettings.setOnClickListener(v->showTools(false));
        binding.buttonGrid.setOnClickListener(v->toggleGrid());
        binding.buttonLanguage.setOnClickListener(v->showLanguage());
        binding.buttonHistory.setOnClickListener(v->showHistory());
        binding.buttonSolve.setOnClickListener(v->{
            if(!profileLoaded){message("Student profile is loading");return;}
            if(binding.studyWhiteboard.isDrawing())return;
            if(!binding.studyWhiteboard.isBlank()&&!lastQuestion.isEmpty()&&lastImage!=null)askTutor(lastQuestion,copyImage(),-1f,true);
            else if(!binding.studyWhiteboard.isBlank())recognize(true);
            else if(current!=null) askTutor(current.optString("question"),null,-1f,true);
            else message("Write a question first");
        });
        binding.studyWhiteboard.setEnabled(false);
        binding.studyWhiteboard.setOnDrawingStarted(this::drawingStarted);
        binding.studyWhiteboard.setOnBoardChanged(this::boardChanged);
        binding.studyWhiteboard.setOnTextRequested((x,y)->{
            EditText input=new EditText(this);input.setSingleLine(true);input.setHint("Enter text");
            new MaterialAlertDialogBuilder(this).setTitle("Add text").setView(input)
                    .setNegativeButton("Cancel",(d,w)->boardChanged())
                    .setPositiveButton("Add",(d,w)->binding.studyWhiteboard.addText(input.getText().toString(),x,y))
                    .show();
        });
        select(StudyWhiteboardView.Tool.PEN);updateButtons();
        loadProfile();
    }
    private boolean alive(){return !isFinishing()&&!isDestroyed();}
    private void loadProfile(){
        new StudentProfileRepository(this).getActiveProfile(new StudentProfileRepository.SingleProfileCallback(){
            @Override public void onSuccess(StudentProfileEntity p){
                if(!alive())return;
                profile=p;profileLoaded=true;
                // No persistent shared history for a missing student profile.
                if(p!=null){
                    prefs=getSharedPreferences("whiteboard_student_"+p.getProfileId(),MODE_PRIVATE);
                    try{savedResults=new JSONArray(prefs.getString("answers","[]"));}catch(Exception ignored){}
                    language=Math.max(0,Math.min(TAGS.length-1,prefs.getInt("language",0)));
                    auto=prefs.getBoolean("auto",true);penColor=prefs.getInt("penColor",INK);width=Math.max(1,Math.min(11,prefs.getInt("penWidth",4)));binding.studyWhiteboard.setPenColor(penColor);binding.studyWhiteboard.setPenWidth(width);binding.studyWhiteboard.setGrid(prefs.getBoolean("grid",false));
                    String draft=prefs.getString("draft","[]");
                    if(!"[]".equals(draft)){
                        restoring=true;binding.studyWhiteboard.post(()->restoreWhenLaidOut(draft));
                    }else{
                        try{current=new JSONObject(prefs.getString("current",""));showCurrent(false);}catch(Exception ignored){}
                    }
                }
                binding.studyWhiteboard.setEnabled(!restoring);refreshSettings();prepareModel();updateButtons();if(current!=null)binding.studyWhiteboard.post(()->{if(current!=null)showCurrent(false);});
            }
            @Override public void onError(@NonNull Exception e){
                if(!alive())return;profileLoaded=true;binding.studyWhiteboard.setEnabled(true);prepareModel();message("Student profile unavailable; history stays in this session.");
            }
        });
    }
    private void restoreWhenLaidOut(String draft){
        if(!alive())return;
        if(binding.studyWhiteboard.getWidth()>0&&binding.studyWhiteboard.getHeight()>0){
            binding.studyWhiteboard.restoreDraft(draft);restoring=false;binding.studyWhiteboard.setEnabled(true);boardChanged();return;
        }
        binding.studyWhiteboard.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
            @Override public void onLayoutChange(View v,int left,int top,int right,int bottom,int ol,int ot,int or,int ob){
                if(right>left&&bottom>top){v.removeOnLayoutChangeListener(this);restoreWhenLaidOut(draft);}
            }
        });
    }
    @Override protected void onStart(){super.onStart();started=true;}
    @Override protected void onStop(){
        started=false;generation++;cancelCountdown();queued=false;
        if(reviewSheet!=null)reviewSheet.dismiss();persist();super.onStop();
    }
    @Override protected void onResume(){super.onResume();if(profileLoaded&&!binding.studyWhiteboard.isBlank()&&current==null)schedule();}
    @Override protected void onDestroy(){
        handler.removeCallbacksAndMessages(null);releaseImage();
        if(latin!=null)latin.close();if(devanagari!=null)devanagari.close();if(digital!=null)digital.close();
        super.onDestroy();
    }
    private void prepareModel(){
        final int lang=language;modelReady=false;
        if(digital!=null){digital.close();digital=null;}
        try{
            DigitalInkRecognitionModelIdentifier id=DigitalInkRecognitionModelIdentifier.fromLanguageTag(TAGS[lang]);
            if(id==null)return;
            DigitalInkRecognitionModel model=DigitalInkRecognitionModel.builder(id).build();
            RemoteModelManager manager=RemoteModelManager.getInstance();
            manager.download(model,new DownloadConditions.Builder().build()).addOnSuccessListener(unused->{
                if(!alive()||lang!=language)return;
                if(digital!=null)digital.close();
                digital=DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(model).build());modelReady=true;
                if(!running&&current==null)binding.boardFooter.setText(auto?"Automatic recognition on":"Automatic recognition off");
            }).addOnFailureListener(e->{
                if(alive()&&lang==language&&current==null)binding.boardFooter.setText("Ink model unavailable · review OCR");
            });
        }catch(Exception ignored){binding.boardFooter.setText("Ink model unavailable · review OCR");}
    }
    private void showLanguage(){
        new MaterialAlertDialogBuilder(this).setTitle("Handwriting language").setSingleChoiceItems(LANGS,language,(dialog,item)->{
            dialog.dismiss();if(item==language)return;
            language=item;generation++;cancelCountdown();prepareModel();refreshSettings();persist();schedule();
        }).setNegativeButton("Cancel",null).show();
    }
    private void select(StudyWhiteboardView.Tool tool){
        binding.studyWhiteboard.setTool(tool);
        binding.textWhiteboardMode.setText(label(tool)+" mode · "+(auto?"Auto recognition":"Manual recognition"));
        int[] colors=SOFT;
        MaterialButton[] buttons={binding.buttonPen,binding.buttonEraser,binding.buttonShapes,binding.buttonUndo,binding.buttonRedo,binding.buttonBoardTools};
        for(int i=0;i<buttons.length;i++){
            buttons[i].setBackgroundTintList(ColorStateList.valueOf(colors[i]));
            boolean selected=i==0&&tool==StudyWhiteboardView.Tool.PEN||i==1&&tool==StudyWhiteboardView.Tool.ERASER||i==2&&tool.ordinal()>1;
            buttons[i].setStrokeWidth(selected?dp(1):0);buttons[i].setStrokeColor(ColorStateList.valueOf(0xff8cb3ef));
        }
    }
    private String label(StudyWhiteboardView.Tool t){
        switch(t){case OVAL:return "Ellipse";case LINE:return "Line";case RECTANGLE:return "Rectangle";
            case TRIANGLE:return "Triangle";case ARROW:return "Arrow";case TEXT:return "Text";case ERASER:return "Eraser";default:return "Pen";}
    }
    private void refreshSettings(){
        binding.buttonLanguage.setText(LANGS[language]+" ▾");
        binding.buttonGrid.setText(binding.studyWhiteboard.usesGrid()?"Grid on ▾":"Grid off ▾");
        binding.buttonPenSettings.setText("● "+width+" dp ▾");binding.buttonPenSettings.setTextColor(penColor);
        binding.boardFooter.setText(auto?"Automatic recognition on":"Automatic recognition off");
        select(binding.studyWhiteboard.getTool());
    }
    private void toggleGrid(){binding.studyWhiteboard.setGrid(!binding.studyWhiteboard.usesGrid());refreshSettings();persist();}
    private void updateButtons(){
        binding.buttonUndo.setEnabled(binding.studyWhiteboard.canUndo());binding.buttonRedo.setEnabled(binding.studyWhiteboard.canRedo());
        binding.buttonUndo.setAlpha(binding.studyWhiteboard.canUndo()?1f:.48f);binding.buttonRedo.setAlpha(binding.studyWhiteboard.canRedo()?1f:.48f);
    }
    private void drawingStarted(){
        if(!profileLoaded)return;
        generation++;queued=false;cancelCountdown();releaseImage();lastQuestion="";
        binding.textWhiteboardCanvasAnswer.animate().cancel();binding.textWhiteboardCanvasAnswer.setTranslationX(0);binding.textWhiteboardCanvasAnswer.setTranslationY(0);
        if(current!=null){current=null;lastQuestion="";persist();}
        idleHeader();binding.boardFooter.setText("Writing…");
    }
    private void boardChanged(){
        if(restoring||!profileLoaded)return;
        generation++;cancelCountdown();lastQuestion="";idleHeader();updateButtons();persist();schedule();
    }
    private void idleHeader(){
        binding.textRecognitionStatus.setText("Write your question");
        binding.resultDivider.setVisibility(View.GONE);binding.resultSource.setVisibility(View.GONE);
        binding.textWhiteboardCanvasAnswer.setVisibility(View.GONE);
    }
    private void cancelCountdown(){handler.removeCallbacks(countdown);binding.countdown.setVisibility(View.GONE);}
    private void schedule(){
        cancelCountdown();
        if(!started||!auto||!profileLoaded||binding.studyWhiteboard.isBlank()||binding.studyWhiteboard.isDrawing())return;
        deadline=SystemClock.uptimeMillis()+3000;handler.post(countdown);
    }
    private boolean valid(int token,int revision){
        return alive()&&started&&token==generation&&revision==binding.studyWhiteboard.getRevision()&&!binding.studyWhiteboard.isDrawing();
    }
    private void slotIdle(){running=false;queued=false;}
    private void recognize(boolean manual){
        if(!started||!profileLoaded||binding.studyWhiteboard.isBlank()||binding.studyWhiteboard.isDrawing())return;
        if(running){queued=true;return;}
        cancelCountdown();running=true;queued=false;int token=generation,rev=binding.studyWhiteboard.getRevision();
        binding.boardFooter.setText("Recognizing handwriting…");
        Bitmap image=binding.studyWhiteboard.createCroppedBitmap();Ink ink=binding.studyWhiteboard.createDigitalInk();
        List<String> candidates=new ArrayList<>();
        if(modelReady&&digital!=null&&ink!=null){
            digital.recognize(ink).addOnCompleteListener(task->{
                if(task.isSuccessful()&&task.getResult()!=null)
                    for(com.google.mlkit.vision.digitalink.common.RecognitionCandidate c:task.getResult().getCandidates())
                        if(candidates.size()<5)candidates.add(c.getText());
                readOcr(image,candidates,manual,token,rev);
            });
        }else readOcr(image,candidates,manual,token,rev);
    }
    private void readOcr(Bitmap image,List<String> candidates,boolean manual,int token,int rev){
        if(!valid(token,rev)){image.recycle();finishSlot();return;}
        TextRecognizer reader=language==0?latin:devanagari;
        reader.process(InputImage.fromBitmap(image,0)).addOnCompleteListener(task->{
            String ocr="";float confidence=-1;
            if(task.isSuccessful()&&task.getResult()!=null){
                Text text=task.getResult();ocr=text.getText();boolean found=false;confidence=1;
                for(Text.TextBlock block:text.getTextBlocks())for(Text.Line line:block.getLines())for(Text.Element e:line.getElements()){
                    found=true;float value=e.getConfidence();
                    if(!Float.isFinite(value)||value<0||value>1){confidence=-1;break;}
                    confidence=Math.min(confidence,value);
                }
                if(!found)confidence=-1;
            }
            if(!valid(token,rev)){image.recycle();finishSlot();return;}
            finishSlot();
            WhiteboardRecognitionPolicy.Decision d=WhiteboardRecognitionPolicy.decide(candidates,ocr,confidence);
            lastQuestion="";releaseImage();lastImage=image;
            if(d.verified)solve(d.text,d.confidence,manual);
            else review(d,manual);
        });
    }
    private void finishSlot(){
        boolean again=queued;slotIdle();
        if(again&&alive()&&started&&current==null)schedule();
    }
    private void review(WhiteboardRecognitionPolicy.Decision d,boolean manual){
        cancelCountdown();binding.textRecognitionStatus.setText("Check recognition");
        binding.textWhiteboardCanvasAnswer.setText(d.text.isEmpty()?"Not recognized":d.text+"?");
        binding.textWhiteboardCanvasAnswer.setTextSize(27);binding.textWhiteboardCanvasAnswer.setVisibility(View.VISIBLE);
        binding.boardFooter.setText("Original handwriting kept until confirmed");
        if(reviewSheet!=null)reviewSheet.dismiss();
        BottomSheetDialog dialog=new BottomSheetDialog(this);reviewSheet=dialog;
        LinearLayout layout=sheet("Review handwriting",dialog);
        text(layout,d.confidence>=0?"Recognition confidence: "+(int)(d.confidence*100)+"% · verify against 95% target":"Confidence unavailable or recognizers disagree · review required",12,0xff8a5c14,true);
        EditText edit=new EditText(this);
        SpannableString highlighted=new SpannableString(d.text);
        if(d.candidates.size()>1){
            String alternative=d.candidates.get(1);for(int i=0;i<d.text.length();i++)if(i>=alternative.length()||d.text.charAt(i)!=alternative.charAt(i))
                highlighted.setSpan(new BackgroundColorSpan(0xffffe4ae),i,i+1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        edit.setText(highlighted);edit.setHint("Edit recognized question");edit.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);layout.addView(edit);
        for(String candidate:d.candidates){
            MaterialButton b=option(candidate,SOFT[0],()->edit.setText(candidate));
            layout.addView(b);
        }
        text(layout,"No automatic answer until you confirm.",11,MUTED,false);
        LinearLayout actions=row();actions.addView(weighted(option("Cancel",SOFT[1],dialog::dismiss)));
        MaterialButton confirm=option("Confirm & solve",SOFT[2],()->{
            String corrected=edit.getText().toString().trim();
            if(corrected.isEmpty()){edit.setError("Enter question or use original image");return;}
            dialog.dismiss();solve(corrected,-1f,manual);
        });actions.addView(weighted(confirm));layout.addView(actions);
        layout.addView(option("Ask AI with original image",SOFT[4],()->{
            dialog.dismiss();askTutor(edit.getText().toString().trim(),copyImage(),-1f,true);
        }));
        dialog.setOnDismissListener(x->{if(reviewSheet==dialog)reviewSheet=null;});dialog.show();
    }
    private Bitmap copyImage(){return lastImage==null?null:lastImage.copy(Bitmap.Config.ARGB_8888,false);}
    private void releaseImage(){if(lastImage!=null){lastImage.recycle();lastImage=null;}}
    private void solve(String question,float confidence,boolean manual){
        if(question.trim().isEmpty()){message("Write a question first");return;}
        lastQuestion=question;
        String answer=WhiteboardMathEvaluator.evaluate(question);
        if(!answer.isEmpty()&&!manual){
            publish(question,answer,"✓ Offline calculation",confidence);return;
        }
        if(!answer.isEmpty()&&manual){publish(question,answer,"✓ Offline calculation",confidence);return;}
        askTutor(question,copyImage(),confidence,manual);
    }
    private void askTutor(String question,Bitmap image,float confidence,boolean manual){
        if(profile==null){
            if(image!=null)image.recycle();message("Select a student profile for Smart AI");return;
        }
        if(running){if(image!=null)image.recycle();message("Please wait for the current question");return;}
        if(question.isEmpty()&&image==null){message("Write a question first");return;}
        running=true;int token=generation,rev=binding.studyWhiteboard.getRevision();
        binding.boardFooter.setText("Smart AI is preparing the answer…");
        // Re-check owner before sending; use existing quota/rate-limit/answer-verification path.
        long owner=profile.getProfileId();
        new StudentProfileRepository(this).getActiveProfile(new StudentProfileRepository.SingleProfileCallback(){
            @Override public void onSuccess(StudentProfileEntity p){
                if(!valid(token,rev)||p==null||p.getProfileId()!=owner){
                    if(image!=null)image.recycle();finishSlot();return;
                }
                String prompt="Read the handwritten question, verify the transcription against the attached image if present. "
                        +"Answer concisely in the student's language and class level; give calculation steps when appropriate. "
                        +"If ambiguous, ask for clarification rather than guessing. Question: "+question;
                FirebaseStudyTutorClient.TutorRequest request=new FirebaseStudyTutorClient.TutorRequest(
                        p.getStudentName(),p.getEducationBoard(),p.getStudentClass(),p.getExplanationLanguage(),
                        inferSubject(question),"",prompt,"","","Standard","","Balanced",true);
                tutor.askQuestionWithResult(request,image,new FirebaseStudyTutorClient.TutorResultCallback(){
                    @Override public void onSuccess(@NonNull SmartTutorAnswerResult answer){
                        if(image!=null)image.recycle();boolean accept=valid(token,rev);finishSlot();
                        if(accept){
                            if(answer.getAnswerSource()==SmartTutorAnswerResult.AnswerSource.LOCAL_FALLBACK){
                                binding.boardFooter.setText("AI unavailable · tap AI to retry");message("AI answer unavailable; original question kept.");
                            }else publish(question.isEmpty()?"Handwritten question":question,answer.getRawAnswerText(),
                                    "✦ "+answer.getAnswerSource().getDisplayLabel(),confidence);
                        }
                    }
                    @Override public void onError(@NonNull Throwable error){
                        if(image!=null)image.recycle();boolean accept=valid(token,rev);finishSlot();
                        if(accept){binding.boardFooter.setText("AI unavailable · tap AI to retry");message("Could not obtain an AI answer. Original question kept.");}
                    }
                });
            }
            @Override public void onError(@NonNull Exception e){
                if(image!=null)image.recycle();finishSlot();if(alive())message("Student profile could not be verified");
            }
        });
    }
    private String inferSubject(String question){
        String s=question.toLowerCase(java.util.Locale.ROOT);
        if(s.matches("[0-9x y.+\\-*/()^%=√×÷−]+") || s.contains("equation") || s.contains("गणित"))return "Mathematics";
        if(s.contains("photosynthesis")||s.contains("cell")||s.contains("प्रकाश संश्लेषण"))return "Biology";
        if(s.contains("chemical")||s.contains("molecule")||s.contains("रासायनिक"))return "Chemistry";
        if(s.contains("velocity")||s.contains("force")||s.contains("त्वरण"))return "Physics";
        if(language==2)return "Sanskrit";
        return "General Studies";
    }
    private void publish(String question,String answer,String source,float confidence){
        if(answer==null||answer.trim().isEmpty()){message("No answer available");return;}
        try{
            JSONObject entry=new JSONObject().put("question",question).put("answer",answer).put("source",source)
                    .put("confidence",(double)confidence).put("time",System.currentTimeMillis());
            // Each successful conversion is persisted immediately, even if the app closes before the next stroke.
            savedResults.put(entry);current=entry;
            binding.studyWhiteboard.resetAfterConversion();releaseImage();lastQuestion=question;persist();showCurrent(true);updateButtons();
        }catch(Exception e){message("Could not save answer");}
    }
    private void showCurrent(boolean animate){
        if(current==null)return;
        String q=current.optString("question"),a=com.tridev.studysaathi.data.ai.LearningDisplayText.clean(current.optString("answer")),source=current.optString("source");
        boolean offline=source.contains("Offline");
        binding.textRecognitionStatus.setText("Current result");binding.resultDivider.setVisibility(View.VISIBLE);
        float conf=(float)current.optDouble("confidence",-1d);
        binding.resultSource.setText(source+" · "+(conf>=0?((int)(conf*100))+"%":"Reviewed"));
        binding.resultSource.setVisibility(View.VISIBLE);
        String display=offline?(a.startsWith("x =")?q+"\n"+a:q.replaceAll("=\\s*$","")+" = "+a):q+"\n\n"+a;
        binding.textWhiteboardCanvasAnswer.setText(com.tridev.studysaathi.ui.widget.LearningTextSpans.render(display));binding.textWhiteboardCanvasAnswer.setTextSize(offline?27:16);
        binding.textWhiteboardCanvasAnswer.setMaxHeight(Math.max(dp(100),binding.studyWhiteboard.getHeight()/2));
        binding.textWhiteboardCanvasAnswer.setOnClickListener(offline?null:v->new MaterialAlertDialogBuilder(this)
                .setTitle(q).setMessage(com.tridev.studysaathi.ui.widget.LearningTextSpans.render(a)).setPositiveButton("Close",null).show());
        binding.textWhiteboardCanvasAnswer.setClickable(!offline);
        binding.textWhiteboardCanvasAnswer.setVisibility(View.VISIBLE);
        binding.textWhiteboardCanvasAnswer.animate().cancel();
        if(animate){
            binding.textWhiteboardCanvasAnswer.setTranslationX(dp(38));binding.textWhiteboardCanvasAnswer.setTranslationY(binding.studyWhiteboard.getHeight()*.30f);
            binding.textWhiteboardCanvasAnswer.setAlpha(.5f);binding.textWhiteboardCanvasAnswer.animate().translationX(0).translationY(0).alpha(1).setDuration(400).start();
        }else{binding.textWhiteboardCanvasAnswer.setTranslationX(0);binding.textWhiteboardCanvasAnswer.setTranslationY(0);binding.textWhiteboardCanvasAnswer.setAlpha(1);}
        binding.boardFooter.setText("Ready for the next question");
    }
    private void persist(){
        if(prefs==null||restoring||!profileLoaded)return;
        prefs.edit().putString("answers",savedResults.toString()).putString("current",current==null?"":current.toString())
                .putString("draft",binding.studyWhiteboard.serializeDraft()).putInt("language",language)
                .putBoolean("auto",auto).putBoolean("grid",binding.studyWhiteboard.usesGrid()).putInt("penColor",penColor).putInt("penWidth",width).apply();
    }
    private Bitmap createResultBitmap(){
        Bitmap b=binding.studyWhiteboard.createBitmap(true);android.graphics.Canvas c=new android.graphics.Canvas(b);
        android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);paint.setColor(INK);paint.setTextSize(dp(21));
        String[] lines=binding.textWhiteboardCanvasAnswer.getText().toString().split("\n");int y=dp(36);
        for(String line:lines){c.drawText(line,dp(12),y,paint);y+=dp(28);}return b;
    }
    private void showHistory(){
        BottomSheetDialog dialog=new BottomSheetDialog(this);LinearLayout layout=sheet("History",dialog);
        text(layout,"Saved questions and answers",12,MUTED,false);
        String previousDate="";DateFormat date=DateFormat.getDateInstance(DateFormat.LONG),time=DateFormat.getTimeInstance(DateFormat.SHORT);
        for(int i=savedResults.length()-1;i>=0;i--){
            JSONObject item=savedResults.optJSONObject(i);if(item==null)continue;
            long when=item.optLong("time");if(current!=null&&when==current.optLong("time"))continue;
            Date stamp=new Date(when);String group=date.format(stamp);
            if(!group.equals(previousDate)){text(layout,group,12,MUTED,true);previousDate=group;}
            LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(11),dp(8),dp(11),dp(8));card.setBackground(bg(SOFT[i%6],10));
            LinearLayout title=row();TextView q=new TextView(this);q.setText(item.optString("question"));q.setTextColor(INK);q.setTextSize(14);q.setTypeface(null,Typeface.BOLD);title.addView(q,new LinearLayout.LayoutParams(0,-2,1));
            TextView clock=new TextView(this);clock.setText(time.format(stamp));clock.setTextSize(11);clock.setTextColor(MUTED);title.addView(clock);card.addView(title);
            TextView a=text(card,com.tridev.studysaathi.data.ai.LearningDisplayText.plain(item.optString("answer")),13,INK,false);a.setMaxLines(3);text(card,item.optString("source"),10,MUTED,false);
            card.setOnClickListener(v->new MaterialAlertDialogBuilder(this).setTitle(item.optString("question"))
                    .setMessage(com.tridev.studysaathi.ui.widget.LearningTextSpans.render(com.tridev.studysaathi.data.ai.LearningDisplayText.clean(item.optString("answer"))+"\n\n"+group+" · "+time.format(stamp))).setPositiveButton("Close",null).show());
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.bottomMargin=dp(6);layout.addView(card,cp);
        }
        if(previousDate.isEmpty())text(layout,"No previous results yet",13,MUTED,false);
        layout.addView(option("Close",SOFT[0],dialog::dismiss));dialog.show();
    }
    private void showTools(boolean shapesOnly){
        BottomSheetDialog dialog=new BottomSheetDialog(this);LinearLayout layout=sheet(shapesOnly?"Drawing tools":"Whiteboard tools",dialog);
        StudyWhiteboardView.Tool[] shapes={StudyWhiteboardView.Tool.LINE,StudyWhiteboardView.Tool.RECTANGLE,StudyWhiteboardView.Tool.OVAL,
                StudyWhiteboardView.Tool.TRIANGLE,StudyWhiteboardView.Tool.ARROW,StudyWhiteboardView.Tool.TEXT};
        for(int r=0;r<2;r++){LinearLayout row=row();for(int i=0;i<3;i++){int idx=r*3+i;StudyWhiteboardView.Tool t=shapes[idx];
            String[] sym={"╱","▭","◯","△","↗","T"};
            row.addView(weighted(option(sym[idx]+"\n"+label(t),SOFT[idx],()->{select(t);dialog.dismiss();})));
        }layout.addView(row);}
        if(!shapesOnly){
            text(layout,"Pen colour",12,MUTED,true);LinearLayout palette=row();
            int[] colors={INK,Color.BLACK,BLUE,0xff237349,0xffaa3037,0xffe6a52a};
            for(int color:colors){MaterialButton b=option("●",0xfff2f5fb,()->{
                penColor=color;binding.studyWhiteboard.setPenColor(color);select(StudyWhiteboardView.Tool.PEN);refreshSettings();persist();
            });b.setTextColor(color);b.setTextSize(22);palette.addView(weighted(b));}layout.addView(palette);
            TextView thick=text(layout,"Stroke thickness · "+width+" dp",12,MUTED,true);
            SeekBar slider=new SeekBar(this);slider.setMax(10);slider.setProgress(width-1);layout.addView(slider);
            slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                @Override public void onProgressChanged(SeekBar s,int value,boolean fromUser){width=value+1;binding.studyWhiteboard.setPenWidth(width);thick.setText("Stroke thickness · "+width+" dp");refreshSettings();}
                @Override public void onStartTrackingTouch(SeekBar s){}
                @Override public void onStopTrackingTouch(SeekBar s){persist();}
            });
            MaterialSwitch grid=new MaterialSwitch(this);grid.setText("Grid background");grid.setChecked(binding.studyWhiteboard.usesGrid());grid.setPadding(dp(8),dp(4),dp(8),dp(4));grid.setBackground(bg(SOFT[2],9));layout.addView(grid);
            grid.setOnCheckedChangeListener((b,on)->{binding.studyWhiteboard.setGrid(on);refreshSettings();persist();});
            MaterialSwitch automatic=new MaterialSwitch(this);automatic.setText("Auto recognition");automatic.setChecked(auto);automatic.setPadding(dp(8),dp(4),dp(8),dp(4));automatic.setBackground(bg(SOFT[4],9));layout.addView(automatic);
            automatic.setOnCheckedChangeListener((b,on)->{auto=on;generation++;cancelCountdown();refreshSettings();persist();if(on)schedule();});
            LinearLayout actions=row();actions.addView(weighted(option("Clear board",SOFT[1],()->{
                dialog.dismiss();new MaterialAlertDialogBuilder(this).setTitle("Clear whiteboard?").setNegativeButton("Cancel",null)
                        .setPositiveButton("Clear",(d,w)->{generation++;current=null;releaseImage();binding.studyWhiteboard.clearBoard();idleHeader();persist();}).show();
            })));actions.addView(weighted(option("Save PNG",SOFT[2],()->{dialog.dismiss();exportBoard.launch("study-saathi-whiteboard.png");})));layout.addView(actions);
            layout.addView(option("Recognize now",SOFT[3],()->{dialog.dismiss();recognize(false);}));
        }
        layout.addView(option("Done",SOFT[0],dialog::dismiss));dialog.show();
    }
    private LinearLayout sheet(String title,BottomSheetDialog dialog){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);layout.setPadding(dp(14),dp(12),dp(14),dp(20));
        layout.setBackground(bg(Color.WHITE,20));scroll.addView(layout);
        LinearLayout top=row();TextView t=new TextView(this);t.setText(title);t.setTextColor(INK);t.setTextSize(19);t.setTypeface(null,Typeface.BOLD);top.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        MaterialButton close=option("×",SOFT[5],dialog::dismiss);top.addView(close,new LinearLayout.LayoutParams(dp(42),dp(42)));layout.addView(top);
        dialog.setContentView(scroll);return layout;
    }
    private TextView text(LinearLayout parent,String value,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(null,Typeface.BOLD);
        v.setPadding(0,dp(5),0,dp(5));parent.addView(v);return v;
    }
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private MaterialButton option(String title,int color,Runnable action){
        MaterialButton b=new MaterialButton(this);b.setText(title);b.setTextColor(BLUE);b.setTextSize(12);b.setAllCaps(false);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(4),dp(4),dp(4),dp(4));b.setCornerRadius(dp(10));b.setBackgroundTintList(ColorStateList.valueOf(color));b.setOnClickListener(v->action.run());return b;
    }
    private View weighted(View v){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(2),dp(2),dp(2),dp(2));v.setLayoutParams(lp);return v;}
    private GradientDrawable bg(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private void message(String s){if(alive())Snackbar.make(binding.getRoot(),s,Snackbar.LENGTH_SHORT).show();}
}
