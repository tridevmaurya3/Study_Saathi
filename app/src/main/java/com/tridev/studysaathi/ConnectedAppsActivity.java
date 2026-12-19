package com.tridev.studysaathi;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.tridev.studysaathi.data.local.entity.StudentProfileEntity;
import com.tridev.studysaathi.data.repository.StudentProfileRepository;
import com.tridev.studysaathi.ui.ProfileIdentity;
import com.tridev.studysaathi.ui.StudyPageChrome;
import com.tridev.studysaathi.ui.widget.StudyChoiceDialog;
import java.util.ArrayList;
import java.util.List;

/** Parent-only connected apps setup. Local consent selection is not a server grant.
 * Explicit test pairing only; no data transport activation.
 */
public final class ConnectedAppsActivity extends AppCompatActivity {
    private final String[] labels={"Student profile","Curriculum & books","Digital chapter text & OCR","Learning progress","Quiz & Smart Exam results"};
    private final boolean[] choices=new boolean[labels.length];
    private final MaterialCheckBox[] boxes=new MaterialCheckBox[labels.length];
    private final List<StudentProfileEntity> profiles=new ArrayList<>();
    private long profileId=-1,profileCreatedAt=-1;
    private LinearLayout content;
    private MaterialButton select;
    private TextView feedback,selection;
    private boolean loaded;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if(!ProfileIdentity.isParentMode()){finish();return;}
        if(state!=null){
            profileId=state.getLong("profile",-1);profileCreatedAt=state.getLong("created",-1);
            boolean[] old=state.getBooleanArray("scopes");if(old!=null&&old.length==choices.length)System.arraycopy(old,0,choices,0,choices.length);
        }
        LinearLayout root=column();root.setFitsSystemWindows(true);root.setBackgroundResource(R.drawable.bg_app_soft_mix);
        root.setPadding(dp(12),dp(6),dp(12),dp(8));
        LinearLayout header=row();header.setTag("study_page_header");header.setBackground(shape(R.color.ss_surface,R.color.ss_outline,18));
        header.setPadding(dp(8),dp(4),dp(8),dp(4));
        MaterialButton back=button("←",false);back.setId(R.id.study_header_back);back.setContentDescription("Back");back.setOnClickListener(v->finish());
        header.addView(back,new LinearLayout.LayoutParams(dp(42),dp(48)));
        LinearLayout title=column();title.addView(label("Connected Apps",16,true,R.color.ss_text_primary));title.addView(label("Family Hub integration",11,false,R.color.ss_text_secondary));header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        add(root,header,0);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        content=column();content.setPadding(0,dp(7),0,dp(8));scroll.addView(content,new ScrollView.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
        StudyPageChrome.apply(this);
        LinearLayout app=card(R.color.ss_surface);
        LinearLayout appRow=row();ImageView icon=new ImageView(this);icon.setImageResource(R.drawable.brand_family_hub);icon.setScaleType(ImageView.ScaleType.FIT_CENTER);icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        appRow.addView(icon,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout names=column();names.setPadding(dp(10),0,0,0);names.addView(label("Family Hub",18,true,R.color.ss_text_primary));names.addView(label("Pairing setup",13,true,R.color.ss_warning));appRow.addView(names,new LinearLayout.LayoutParams(0,-2,1));add(app,appRow,0);
        MaterialButton open=button("Open Family Hub",false);open.setIconResource(R.drawable.brand_family_hub);open.setIconTint(null);open.setIconSize(dp(24));open.setOnClickListener(v->openApp());add(app,open,7);
        feedback=label("",13,false,R.color.ss_text_secondary);feedback.setVisibility(View.GONE);add(app,feedback,4);
        add(content,app,0);
        LinearLayout setup=card(R.color.ss_surface);
        add(setup,label("Data Sharing Permissions",16,true,R.color.ss_text_primary),0);
        add(setup,label("Select a student and prepare the categories you want to share. Nothing is transferred yet.",13,false,R.color.ss_text_secondary),4);
        select=button("Loading students…",false);select.setEnabled(false);select.setOnClickListener(v->chooseStudent());add(setup,select,7);
        for(int n=0;n<labels.length;n++){
            final int index=n;MaterialCheckBox box=new MaterialCheckBox(this);boxes[n]=box;box.setText(labels[n]);box.setTextSize(14);box.setTextColor(getColor(R.color.ss_text_primary));box.setMinHeight(dp(48));
            box.setButtonTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{getColor(R.color.ss_primary),getColor(R.color.ss_text_secondary)}));
            box.setBackground(shape(R.color.ss_surface_soft,R.color.ss_outline,12));box.setPadding(dp(8),0,dp(8),0);box.setChecked(choices[n]);
            box.setOnCheckedChangeListener((b,checked)->{choices[index]=checked;updateSelection();});add(setup,box,4);
        }
        selection=label("",13,true,R.color.ss_primary);add(setup,selection,6);
        add(setup,label("Original scanned PDFs and images are never included in this digital sharing flow.",13,false,R.color.ss_text_secondary),6);
        add(content,setup,7);
        LinearLayout stateCard=card(R.color.ss_yellow_soft);stateCard.setBackground(shape(R.color.ss_yellow_soft,R.color.ss_yellow_border,18));
        if(com.tridev.studysaathi.family.DigitalStudyIntegrationSession.configured()){
            try{
                new com.tridev.studysaathi.family.DigitalStudyPairingPanel(this,stateCard,
                        com.tridev.studysaathi.family.DigitalStudyIntegrationSession.open(this),
                        new com.tridev.studysaathi.family.DigitalStudyPairingPanel.Consent(){
                            public long profileId(){return loaded&&selectedProfileExists()?profileId:-1;}
                            public long createdAt(){return profileCreatedAt;}
                            public java.util.List<String> scopes(){
                                String[] keys={"profile","curriculum","digital_content","progress","quiz_results"};
                                java.util.List<String> result=new java.util.ArrayList<>();
                                for(int i=0;i<choices.length;i++)if(choices[i])result.add(keys[i]);return result;
                            }
                        });
            }catch(RuntimeException error){stateCard.removeAllViews();add(stateCard,label("Integration setup invalid. Pairing remains disabled.",15,true,R.color.ss_warning),0);}
        }else{
            add(stateCard,label("Pairing unavailable",15,true,R.color.ss_warning),0);
            add(stateCard,label("Shared integration test service has not been configured. Pairing, background sync and live records remain disabled.",13,false,R.color.ss_text_primary),4);
        }
        add(content,stateCard,7);updateSelection();loadProfiles();
    }
    @Override protected void onResume(){super.onResume();if(!ProfileIdentity.isParentMode())finish();}
    private boolean selectedProfileExists(){
        for(StudentProfileEntity p:profiles)if(p.getProfileId()==profileId&&p.getCreatedAt()==profileCreatedAt)return true;
        return false;
    }
    private void loadProfiles(){
        new StudentProfileRepository(this).getAllProfiles(new StudentProfileRepository.ProfilesCallback(){
            @Override public void onSuccess(@NonNull List<StudentProfileEntity> rows){
                if(isFinishing()||isDestroyed()||!ProfileIdentity.isParentMode())return;
                profiles.clear();for(StudentProfileEntity p:rows)if(p.getProfileId()>0&&p.getCreatedAt()>0)profiles.add(p);
                loaded=true;updateSelection();
            }
            @Override public void onError(@NonNull Exception error){
                if(isFinishing()||isDestroyed())return;select.setText("Retry loading students");select.setEnabled(true);select.setOnClickListener(v->{select.setEnabled(false);select.setText("Loading students…");loadProfiles();});
            }
        });
    }
    private void chooseStudent(){
        if(!loaded||profiles.isEmpty()||!ProfileIdentity.isParentMode())return;
        String[] names=new String[profiles.size()];int chosen=-1;
        for(int i=0;i<profiles.size();i++){StudentProfileEntity p=profiles.get(i);names[i]=p.getStudentName()+" • "+p.getStudentClass();if(p.getProfileId()==profileId&&p.getCreatedAt()==profileCreatedAt)chosen=i;}
        StudyChoiceDialog.show(this,"Select student",names,chosen,(d,index)->{
            if(!ProfileIdentity.isParentMode())return;
            StudentProfileEntity p=profiles.get(index);
            if(profileId!=p.getProfileId()||profileCreatedAt!=p.getCreatedAt()){
                profileId=p.getProfileId();profileCreatedAt=p.getCreatedAt();
                for(int n=0;n<choices.length;n++){choices[n]=false;boxes[n].setChecked(false);}
            }
            updateSelection();
        });
    }
    private void updateSelection(){
        if(selection==null)return;
        int count=0;for(boolean checked:choices)if(checked)count++;
        StudentProfileEntity chosen=null;for(StudentProfileEntity p:profiles)if(p.getProfileId()==profileId&&p.getCreatedAt()==profileCreatedAt){chosen=p;break;}
        if(loaded){select.setText(chosen==null?(profiles.isEmpty()?"No students available":"Select student ▾"):chosen.getStudentName()+" ▾");select.setEnabled(!profiles.isEmpty());select.setOnClickListener(v->chooseStudent());}
        selection.setText((chosen==null?"Select a student":chosen.getStudentName())+" • "+count+" categories selected (local only)");
    }
    private void openApp(){
        try{startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage("com.tridev.familyhub"));feedback.setVisibility(View.GONE);}
        catch(ActivityNotFoundException|SecurityException e){feedback.setText("Family Hub is not available on this device.");feedback.setVisibility(View.VISIBLE);}
    }
    @Override protected void onSaveInstanceState(@NonNull Bundle out){super.onSaveInstanceState(out);out.putLong("profile",profileId);out.putLong("created",profileCreatedAt);out.putBooleanArray("scopes",choices);}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private GradientDrawable shape(int fill,int outline,int radius){GradientDrawable d=new GradientDrawable();d.setColor(getColor(fill));d.setCornerRadius(dp(radius));d.setStroke(dp(1),getColor(outline));return d;}
    private LinearLayout card(int color){LinearLayout l=column();l.setPadding(dp(12),dp(9),dp(12),dp(9));l.setBackground(shape(color,R.color.ss_outline,18));return l;}
    private TextView label(String value,int size,boolean bold,int color){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(getColor(color));if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private MaterialButton button(String value,boolean primary){MaterialButton b=new MaterialButton(this);b.setText(value);b.setAllCaps(false);b.setTextSize(14);b.setMinHeight(dp(48));b.setMinWidth(0);b.setInsetTop(0);b.setInsetBottom(0);b.setCornerRadius(dp(16));b.setBackgroundTintList(ColorStateList.valueOf(getColor(primary?R.color.ss_primary:R.color.ss_blue_soft)));b.setTextColor(getColor(primary?R.color.ss_on_primary:R.color.ss_primary));b.setStrokeWidth(dp(1));b.setStrokeColor(ColorStateList.valueOf(getColor(R.color.ss_blue_border)));return b;}
    private void add(LinearLayout parent,View child,int gap){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(gap);parent.addView(child,lp);}
}
