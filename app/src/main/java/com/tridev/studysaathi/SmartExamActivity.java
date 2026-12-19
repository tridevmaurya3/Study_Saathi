package com.tridev.studysaathi;

import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.text.*;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tridev.studysaathi.data.ai.*;
import com.tridev.studysaathi.data.exam.ExamRules;
import com.tridev.studysaathi.data.exam.SmartExamResultStore;
import com.tridev.studysaathi.data.learning.DigitalChapterReference;
import com.tridev.studysaathi.data.local.entity.*;
import com.tridev.studysaathi.data.repository.*;
import java.util.*;

public final class SmartExamActivity extends AppCompatActivity {
    private static volatile boolean running;
    public static boolean isExamRunning(){return running;}
    private final Handler main=new Handler(Looper.getMainLooper());
    private LinearLayout root,body;
    private TextView timer,status;
    private View subjectField,chapterField;
    private MaterialButton start;
    private ProgressBar generationProgress;
    private StudentProfileEntity profile;
    private List<SchoolSubjectEntity> subjects=new ArrayList<>();
    private List<SchoolBookChapterEntity> chapters=new ArrayList<>();
    private SchoolSubjectEntity subject;
    private SchoolBookChapterEntity chapter;
    private String preferredSubject="",preferredChapter="",reference="";
    private int count=10,marks=20,minutes=15,request=0;
    private String difficulty="Mixed",format="Mixed";
    private boolean generating=false,onlyMistakes=false,resultSaveFailed=false;
    private ExamRules.Session session;
    private final Runnable tick=new Runnable(){public void run(){
        if(session==null||session.submitted||isFinishing())return;
        long now=SystemClock.elapsedRealtime(),left=session.remaining(now);
        if(left==0){finishExam();return;}
        if(timer!=null)timer.setText(clock(left));main.postDelayed(this,250);
    }};
    public static void open(Context context,FirebaseStudyTutorClient.TutorRequest request){
        Intent i=new Intent(context,SmartExamActivity.class);
        i.putExtra("subject",request.getSubjectName()).putExtra("chapter",request.getChapterTitle())
         .putExtra("profile",request.getExamProfileId()).putExtra("student",request.getStudentName());
        if(!(context instanceof android.app.Activity))i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(i);
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        preferredSubject=getIntent().getStringExtra("subject");preferredChapter=getIntent().getStringExtra("chapter");
        if(preferredSubject==null)preferredSubject="";if(preferredChapter==null)preferredChapter="";
        if(state!=null){
            session=(ExamRules.Session)state.getSerializable("exam");
            count=state.getInt("count",10);marks=state.getInt("marks",20);minutes=state.getInt("minutes",15);
            difficulty=state.getString("difficulty","Mixed");format=state.getString("format","Mixed");
            preferredSubject=state.getString("subject",preferredSubject);preferredChapter=state.getString("chapter",preferredChapter);
        }
        getOnBackPressedDispatcher().addCallback(this,new androidx.activity.OnBackPressedCallback(true){
            @Override public void handleOnBackPressed(){exitExam();}
        });
        if(session!=null){
            running=!session.submitted;
            if(session.submitted){saveSubmittedResult();showResult();}else if(session.remaining(SystemClock.elapsedRealtime())==0)finishExam();else showQuestion();
        }else showSetup();
        loadProfile();
    }
    private boolean alive(){return !isFinishing()&&!isDestroyed();}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private int c(int res){return getColor(res);}
    private GradientDrawable shape(int fill,int outline,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(c(fill));d.setCornerRadius(dp(radius));if(outline!=0)d.setStroke(dp(1),c(outline));return d;
    }
    private StateListDrawable controlBackground(int state,int activeFill,int activeBorder){
        StateListDrawable background=new StateListDrawable();
        background.addState(new int[]{state},shape(activeFill,activeBorder,12));
        background.addState(new int[]{},shape(R.color.ss_surface_soft,R.color.ss_outline,12));
        return background;
    }
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView label(String text,int sp,boolean bold,int color){
        TextView t=new TextView(this);t.setText(text);t.setTextSize(sp);t.setTextColor(c(color));if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
    }
    private MaterialButton button(String text,boolean primary,Runnable action){
        MaterialButton b=new MaterialButton(this);b.setText(text);b.setAllCaps(false);b.setTextSize(15);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(dp(48));b.setInsetTop(0);b.setInsetBottom(0);b.setCornerRadius(dp(16));
        b.setPadding(dp(6),dp(6),dp(6),dp(6));b.setBackgroundTintList(ColorStateList.valueOf(c(primary?R.color.ss_primary:R.color.ss_surface)));
        b.setStrokeWidth(primary?0:dp(1));b.setStrokeColor(ColorStateList.valueOf(c(R.color.ss_outline)));
        b.setTextColor(c(primary?android.R.color.white:R.color.ss_primary));b.setOnClickListener(v->action.run());return b;
    }
    private void add(LinearLayout target,View v,int gap){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(gap);target.addView(v,p);}
    private void cell(LinearLayout target,View v,int gap){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMarginEnd(dp(gap));target.addView(v,p);}
    private LinearLayout card(int color){LinearLayout l=column();l.setPadding(dp(12),dp(10),dp(12),dp(10));l.setBackground(shape(color,R.color.ss_outline,18));return l;}
    private void screen(String subtitle){
        root=column();root.setBackgroundResource(R.drawable.bg_app_soft_mix);root.setPadding(dp(12),dp(6),dp(12),dp(8));
        LinearLayout header=row();header.setTag("study_page_header");header.setBackground(shape(R.color.ss_surface,R.color.ss_outline,18));header.setPadding(dp(8),dp(4),dp(8),dp(4));
        MaterialButton back=button("←",false,this::exitExam);back.setId(R.id.study_header_back);back.setContentDescription("Back");header.addView(back,new LinearLayout.LayoutParams(dp(42),dp(48)));
        LinearLayout title=column();title.addView(label("Smart Exam",20,true,R.color.ss_text_primary));title.addView(label(subtitle,13,false,R.color.ss_text_secondary));header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        add(root,header,0);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);body=column();body.setPadding(0,dp(8),0,dp(8));scroll.addView(body,new ScrollView.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
        com.tridev.studysaathi.ui.StudyPageChrome.apply(this);
    }
    private String subjectName(){return subject==null?(preferredSubject.isEmpty()?"Select Subject":preferredSubject):subject.getBilingualDisplayName();}
    private String chapterName(){return chapter==null?(preferredChapter.isEmpty()?"Select Chapter":preferredChapter):"Chapter "+chapter.getChapterNumber()+" — "+chapter.getDisplayTitle();}
    private View selector(String heading,String value,Runnable action){return selector(heading,value,R.color.ss_surface,action);}
    private View selector(String heading,String value,int fill,Runnable action){
        LinearLayout box=column();box.setPadding(dp(10),dp(8),dp(10),dp(8));box.setMinimumHeight(dp(52));box.setBackground(shape(fill,R.color.ss_outline,16));
        add(box,label(heading,12,false,R.color.ss_text_secondary),0);LinearLayout line=row();
        cell(line,label(value,16,true,R.color.ss_text_primary),4);line.addView(label("▾",16,false,R.color.ss_text_secondary));add(box,line,2);
        box.setFocusable(true);box.setContentDescription(heading+": "+value);box.setOnClickListener(v->action.run());return box;
    }
    private void showSetup(){
        main.removeCallbacks(tick);screen("Chapter mock test");
        subjectField=selector("Select Subject",subjectName(),this::chooseSubject);add(body,subjectField,0);
        chapterField=selector("Select Chapter",chapterName(),this::chooseChapter);add(body,chapterField,6);
        LinearLayout settings=card(R.color.ss_surface);add(settings,label("Test settings",20,true,R.color.ss_text_primary),0);
        LinearLayout values=row();cell(values,selector("Questions",String.valueOf(count),R.color.ss_blue_soft,()->pick("Questions",new String[]{"5","10","15"},v->{count=Integer.parseInt(v);if(marks<count)marks=count*2;showSetup();})),6);
        cell(values,selector("Total marks",String.valueOf(marks),R.color.ss_green_soft,()->pick("Total marks",new String[]{"15","20","30","50"},v->{marks=Integer.parseInt(v);showSetup();})),6);
        cell(values,selector("Duration",minutes+" min",R.color.ss_yellow_soft,()->pick("Duration",new String[]{"5","10","15","20","30"},v->{minutes=Integer.parseInt(v);showSetup();})),0);add(settings,values,8);
        add(settings,label("Difficulty",15,false,R.color.ss_text_secondary),8);LinearLayout difficulties=row();
        for(String d:new String[]{"Easy","Mixed","Hard"})cell(difficulties,button(d,d.equals(difficulty),()->{if(!generating){difficulty=d;showSetup();}}),d.equals("Hard")?0:4);
        add(settings,difficulties,4);
        add(settings,selector("Question format",displayFormat(format),()->pick("Question format",new String[]{"Mixed","MCQ","True / False","Fill in blanks","Written"},v->{format="MCQ".equals(v)?"mcq":"True / False".equals(v)?"truefalse":"Fill in blanks".equals(v)?"fill":"Written".equals(v)?"written":"Mixed";showSetup();})),8);
        TextView locked=label("🔒  Answers hidden until submission",15,true,R.color.ss_primary);locked.setPadding(dp(10),dp(10),dp(10),dp(10));locked.setBackground(shape(R.color.ss_teal_soft,0,12));add(settings,locked,8);
        status=label(generating?"Preparing question paper…":reference.isEmpty()?"Select an approved chapter":"Source: approved chapter pages",13,false,R.color.ss_text_secondary);add(settings,status,8);
        generationProgress=null;
        if(generating){generationProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);generationProgress.setMax(count);generationProgress.setProgressTintList(ColorStateList.valueOf(c(R.color.ss_primary)));add(settings,generationProgress,6);}
        start=button(generating?"Preparing question paper…":"Start Test",true,this::startExam);start.setEnabled(!generating&&profile!=null&&!reference.isEmpty()&&marks>=count);add(settings,start,10);add(settings,button("Cancel",false,generating?this::cancelGeneration:this::exitExam),5);add(body,settings,8);
    }
    private String displayFormat(String s){switch(s){case "mcq":return "MCQ";case "truefalse":return "True / False";case "fill":return "Fill in blanks";case "written":return "Written";default:return "Mixed";}}
    private interface Choice{void selected(String value);}
    private void pick(String title,String[] values,Choice action){if(generating)return;String current="Questions".equals(title)?String.valueOf(count):"Total marks".equals(title)?String.valueOf(marks):"Duration".equals(title)?String.valueOf(minutes):displayFormat(format); String[] labels=values.clone(); if("Duration".equals(title))for(int i=0;i<labels.length;i++)labels[i]+=" min"; com.tridev.studysaathi.ui.widget.StudyChoiceDialog.show(this,title,labels,java.util.Arrays.asList(values).indexOf(current),(d,i)->action.selected(values[i]));}
    private void loadProfile(){
        long id=getIntent().getLongExtra("profile",0);StudentProfileRepository repo=new StudentProfileRepository(this);
        StudentProfileRepository.SingleProfileCallback cb=new StudentProfileRepository.SingleProfileCallback(){
            public void onSuccess(StudentProfileEntity p){if(!alive())return;String expected=getIntent().getStringExtra("student");
                if(p==null||(id<=0&&expected!=null&&!expected.isEmpty()&&!expected.equals(p.getStudentName()))){if(session==null)message("Student profile unavailable.");return;}
                profile=p;loadSubjects();}
            public void onError(@NonNull Exception e){if(session==null)message("Student profile unavailable.");}
        };
        if(id>0)repo.getProfileById(id,cb);else repo.getActiveProfile(cb);
    }
    private void loadSubjects(){new SchoolSubjectRepository(this).getSubjectsForProfile(profile.getProfileId(),true,new SchoolSubjectRepository.SubjectsCallback(){
        public void onSuccess(@NonNull List<SchoolSubjectEntity> list){if(!alive())return;subjects=new ArrayList<>(list);if(session!=null){return;}for(SchoolSubjectEntity s:list){if(s.getSubjectNameEnglish().equalsIgnoreCase(preferredSubject)||s.getSubjectNameHindi().equalsIgnoreCase(preferredSubject)||s.getBilingualDisplayName().equalsIgnoreCase(preferredSubject)){setSubject(s);return;}}if(!list.isEmpty())setSubject(list.get(0));else message("No confirmed subjects.");}
        public void onError(@NonNull Exception e){if(session==null)message("Subjects unavailable.");}
    });}
    private void chooseSubject(){if(generating||subjects.isEmpty())return;List<SchoolSubjectEntity> choices=new ArrayList<>(subjects);String[] names=new String[choices.size()];for(int i=0;i<names.length;i++)names[i]=choices.get(i).getBilingualDisplayName();com.tridev.studysaathi.ui.widget.StudyChoiceDialog.show(this,"Select Subject",names,choices.indexOf(subject),(d,i)->{preferredChapter="";setSubject(choices.get(i));});}
    private void setSubject(SchoolSubjectEntity s){subject=s;chapter=null;reference="";chapters.clear();int token=++request;showSetup();new ChildSchoolBookChapterRepository(this).getChildChaptersForSubject(s.getSubjectRowId(),new ChildSchoolBookChapterRepository.ChildChaptersCallback(){
        public void onSuccess(@NonNull ChildSchoolBookChapterRepository.ChildChapterResult result){if(!alive()||token!=request)return;chapters=new ArrayList<>(result.getChapters());for(SchoolBookChapterEntity ch:chapters){if(ch.getDisplayTitle().equalsIgnoreCase(preferredChapter)||ch.getChapterTitleHindi().equalsIgnoreCase(preferredChapter)||chapterTitle(ch).equalsIgnoreCase(preferredChapter)){setChapter(ch);return;}}if(!chapters.isEmpty())setChapter(chapters.get(0));else message("No approved chapters for this subject.");}
        public void onError(@NonNull Exception e){if(token==request)message("Chapters unavailable.");}
    });}
    private String chapterTitle(SchoolBookChapterEntity ch){return "Chapter "+ch.getChapterNumber()+" — "+ch.getDisplayTitle();}
    private void chooseChapter(){if(generating||chapters.isEmpty())return;List<SchoolBookChapterEntity> choices=new ArrayList<>(chapters);String[] names=new String[choices.size()];for(int i=0;i<names.length;i++)names[i]=chapterTitle(choices.get(i));com.tridev.studysaathi.ui.widget.StudyChoiceDialog.show(this,"Select Chapter",names,choices.indexOf(chapter),(d,i)->setChapter(choices.get(i)));}
    private void setChapter(SchoolBookChapterEntity ch){chapter=ch;reference="";int token=++request;showSetup();DigitalChapterReference.load(this,ch.getChapterRowId(),new DigitalChapterReference.Callback(){
        public void onLoaded(DigitalChapterReference ref){if(!alive()||token!=request)return;reference=ref.hasText()?ref.forQuestion("Chapter review and examination questions"):"";showSetup();}
        public void onError(Exception e){if(token==request)message("Approved chapter unavailable.");}
    });}
    private void message(String msg){if(alive()&&status!=null)status.setText(msg);}
    private void cancelGeneration(){if(!generating)return;request++;generating=false;showSetup();}
    private void startExam(){if(generating||profile==null||chapter==null||reference.isEmpty()||marks<count)return;generating=true;showSetup();int token=++request;
        final String s=subjectName(),ch=chapterName();
        final long examProfileId=profile.getProfileId(),examProfileCreatedAt=profile.getCreatedAt();
        final String examHost=com.tridev.studysaathi.family.DigitalStudyQuizIdentity.currentHostKey();
        SmartExamGenerator.generate(s,ch,profile.getStudentClass(),profile.getExplanationLanguage(),reference,count,marks,difficulty,format,new SmartExamGenerator.Callback(){
            @Override public boolean isActive(){return alive()&&token==request&&generating;}
            @Override public void progress(int verified,int total){if(!isActive())return;message("Preparing question paper…\n"+verified+" of "+total+" questions verified");if(generationProgress!=null)generationProgress.setProgress(verified);}
            public void ready(List<ExamRules.Question> paper){if(!alive()||token!=request)return;generating=false;session=new ExamRules.Session(paper,s,ch,minutes*60,SystemClock.elapsedRealtime());session.resultId=UUID.randomUUID().toString();session.resultProfileId=examProfileId;session.resultProfileCreatedAt=examProfileCreatedAt;session.resultHostKey=examHost!=null&&examHost.equals(com.tridev.studysaathi.family.DigitalStudyQuizIdentity.currentHostKey())?examHost:null;running=true;onlyMistakes=false;showQuestion();}
            public void error(String error){if(!alive()||token!=request)return;generating=false;showSetup();message(error);}
        });
    }
    private String clock(long secs){return String.format(Locale.ROOT,"%02d:%02d",secs/60,secs%60);}
    private com.tridev.studysaathi.ui.widget.StructuredOcrView structured(String value,float size) {
        com.tridev.studysaathi.ui.widget.StructuredOcrView view=new com.tridev.studysaathi.ui.widget.StructuredOcrView(this);
        view.setTextSize(size);view.setText(value);return view;
    }
    private void showQuestion(){
        if(session==null||session.submitted)return;if(session.remaining(SystemClock.elapsedRealtime())==0){finishExam();return;}
        main.removeCallbacks(tick);screen(session.subject+" • "+session.chapter);int index=session.index;ExamRules.Question q=session.questions.get(index);
        LinearLayout stats=card(R.color.ss_surface),statsRow=row();timer=label(clock(session.remaining(SystemClock.elapsedRealtime())),22,true,R.color.ss_text_primary);cell(statsRow,timer,4);cell(statsRow,label("Question "+(index+1)+" / "+session.questions.size(),14,true,R.color.ss_text_primary),4);cell(statsRow,label(session.total()+" marks",15,true,R.color.ss_primary),0);add(stats,statsRow,0);
        ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(session.questions.size());progress.setProgress(index+1);progress.setProgressTintList(ColorStateList.valueOf(c(R.color.ss_primary)));add(stats,progress,6);add(body,stats,0);
        LinearLayout question=card(R.color.ss_surface);LinearLayout qHeader=row();cell(qHeader,label("Question "+(index+1),18,true,R.color.ss_primary),0);qHeader.addView(label(q.marks+" marks",15,true,R.color.ss_primary));add(question,qHeader,0);add(question,structured(q.text,18),12);
        if(!q.options.isEmpty()){
            RadioGroup group=new RadioGroup(this);for(String option:q.options){RadioButton radio=new RadioButton(this);radio.setId(View.generateViewId());radio.setText(option);radio.setTextSize(17);radio.setMinHeight(dp(50));radio.setTextColor(c(R.color.ss_text_primary));
                radio.setButtonTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{c(R.color.ss_primary),c(R.color.ss_text_secondary)}));
                radio.setBackground(controlBackground(android.R.attr.state_checked,R.color.ss_blue_soft,R.color.ss_blue_border));
                radio.setPadding(dp(10),dp(6),dp(10),dp(6));
                RadioGroup.LayoutParams optionParams=new RadioGroup.LayoutParams(-1,-2);optionParams.bottomMargin=dp(5);group.addView(radio,optionParams);if(option.equals(session.answers[index]))radio.setChecked(true);}
            group.setOnCheckedChangeListener((g,id)->{RadioButton radio=g.findViewById(id);if(radio!=null)session.answer(index,radio.getText().toString(),SystemClock.elapsedRealtime());});add(question,group,8);
        }else{EditText answer=new EditText(this);answer.setHint("Write your answer");answer.setTextSize(17);answer.setTextColor(c(R.color.ss_text_primary));answer.setHintTextColor(c(R.color.ss_text_secondary));answer.setBackgroundTintList(null);answer.setBackground(controlBackground(android.R.attr.state_focused,R.color.ss_surface,R.color.ss_primary));answer.setPadding(dp(12),dp(10),dp(12),dp(10));answer.setMinHeight(dp(48));answer.setGravity(Gravity.TOP|Gravity.START);answer.setMinLines("written".equals(q.type)?3:1);answer.setText(session.answers[index]);answer.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int c){session.answer(index,s.toString(),SystemClock.elapsedRealtime());}public void afterTextChanged(Editable e){}});add(question,answer,8);}
        add(body,question,8);
        LinearLayout numbers=card(R.color.ss_surface);for(int i=0;i<session.questions.size();i+=5){LinearLayout line=row();for(int j=i;j<Math.min(i+5,session.questions.size());j++){final int k=j;MaterialButton b=button((session.review[j]?"★ ":"")+(j+1),j==index,()->{session.index=k;showQuestion();});if(j!=index&&session.answered(j))b.setBackgroundTintList(ColorStateList.valueOf(c(R.color.ss_blue_soft)));cell(line,b,4);}add(numbers,line,i==0?0:4);}add(body,numbers,8);
        add(body,button(session.review[index]?"Marked for review ★":"Mark for review",false,()->{session.mark(index,SystemClock.elapsedRealtime());showQuestion();}),6);
        LinearLayout nav=row();MaterialButton prev=button("Previous",false,()->{session.index--;showQuestion();});prev.setEnabled(index>0);cell(nav,prev,6);MaterialButton next=button("Next",true,()->{session.index++;showQuestion();});next.setEnabled(index+1<session.questions.size());cell(nav,next,0);add(root,nav,5);add(root,button("Submit Test",false,this::confirmSubmit),5);main.post(tick);
    }
    private void confirmSubmit(){new MaterialAlertDialogBuilder(this).setTitle("Submit test?").setMessage(session.skipped()+" unanswered questions. Answers become visible after submission.").setNegativeButton("Continue",null).setPositiveButton("Submit",(d,w)->finishExam()).show();}
    private void finishExam(){if(session==null)return;session.submit(SystemClock.elapsedRealtime());running=false;main.removeCallbacks(tick);saveSubmittedResult();showResult();}
    private void saveSubmittedResult(){
        if(session==null||!session.submitted)return;
        if(session.resultSubmittedWallTime<=0)session.resultSubmittedWallTime=System.currentTimeMillis();
        resultSaveFailed=!new SmartExamResultStore(this).save(session);
    }
    private void showResult(){
        main.removeCallbacks(tick);screen(session.subject+" • "+session.chapter);
        LinearLayout score=card(R.color.ss_surface);LinearLayout metrics=row();cell(metrics,label(session.earned()+" / "+session.total(),30,true,R.color.ss_text_primary),4);cell(metrics,label(Math.round(100f*session.earned()/session.total())+"%",30,true,R.color.ss_primary),0);add(score,metrics,0);
        int pending=session.pendingCount(),wrong=session.questions.size()-session.correctCount()-session.skipped()-pending;
        add(score,label(session.correctCount()+" Correct   •   "+wrong+" Incorrect   •   "+session.skipped()+" Skipped",14,true,R.color.ss_text_primary),6);
        if(pending>0)add(score,label(pending+" written answers need manual review. Score is provisional.",14,true,R.color.ss_text_secondary),4);
        add(score,label("Time used "+clock(Math.max(0,session.durationSeconds-session.remaining(session.submittedAt)))+" / "+clock(session.durationSeconds),14,false,R.color.ss_text_secondary),8);add(body,score,0);
        if(resultSaveFailed){
            LinearLayout warning=card(R.color.ss_yellow_soft);warning.setBackground(shape(R.color.ss_yellow_soft,R.color.ss_yellow_border,18));
            add(warning,label("Result not saved to history",15,true,R.color.ss_warning),0);
            boolean canRetry=!SmartExamResultStore.summary(session).isEmpty();
            add(warning,label(canRetry?"Your result is still available below. Try saving it again.":"This attempt has no valid saved student or attempt ID. Review the result below.",13,false,R.color.ss_text_primary),4);
            if(canRetry)add(warning,button("Retry save",false,()->{saveSubmittedResult();showResult();}),6);
            add(body,warning,8);
        }
        add(body,label("Answer review",20,true,R.color.ss_text_primary),10);
        for(int i=0;i<session.questions.size();i++){if(onlyMistakes&&session.correct(i))continue;ExamRules.Question q=session.questions.get(i);LinearLayout item=card(R.color.ss_surface);
            add(item,label("Question "+(i+1)+"   •   "+(session.pending(i)?"Review":(session.correct(i)?q.marks:0)+"/"+q.marks+" marks"),16,true,R.color.ss_primary),0);
            add(item,structured(q.text,17),6);
            TextView chosen=label("Your answer: "+(session.answered(i)?session.answers[i]:"Not answered"),15,false,R.color.ss_text_primary);
            chosen.setPadding(dp(8),dp(6),dp(8),dp(6));chosen.setBackground(shape(session.correct(i)?R.color.ss_green_soft:R.color.ss_surface_soft,0,10));add(item,chosen,6);
            TextView correct=label("Correct answer: "+q.correct,15,true,R.color.ss_text_primary);correct.setPadding(dp(8),dp(6),dp(8),dp(6));correct.setBackground(shape(R.color.ss_green_soft,0,10));add(item,correct,5);
            add(item,structured("Explanation: "+q.explanation,14),6);add(item,label(q.page>0?"Chapter evidence • Page "+q.page:"Approved chapter summary",13,true,R.color.ss_primary),4);add(item,structured(q.evidence,13),3);add(body,item,6);
        }
        LinearLayout actions=row();cell(actions,button(onlyMistakes?"All answers":"Review mistakes",false,()->{onlyMistakes=!onlyMistakes;showResult();}),6);cell(actions,button("Retake test",true,()->{preferredSubject=session.subject;preferredChapter=session.chapter;session=null;onlyMistakes=false;resultSaveFailed=false;showSetup();if(profile!=null)loadSubjects();else loadProfile();}),0);add(root,actions,5);
    }
    private void exitExam(){if(session!=null&&!session.submitted)new MaterialAlertDialogBuilder(this).setTitle("Leave test?").setMessage("Submit the current attempt before leaving.").setNegativeButton("Continue",null).setPositiveButton("Submit",(d,w)->finishExam()).show();else finish();}
    @Override protected void onSaveInstanceState(@NonNull Bundle out){super.onSaveInstanceState(out);out.putSerializable("exam",session);out.putInt("count",count);out.putInt("marks",marks);out.putInt("minutes",minutes);out.putString("difficulty",difficulty);out.putString("format",format);out.putString("subject",subjectName());out.putString("chapter",chapterName());}
    @Override protected void onDestroy(){main.removeCallbacks(tick);request++;if(isFinishing())running=false;super.onDestroy();}
}
