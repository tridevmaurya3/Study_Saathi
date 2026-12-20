package com.tridev.studysaathi.family;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tridev.studysaathi.R;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Owner-approved themed consent design; actual action is local-only debug staging. */
final class DigitalStudyExtendedConsentDialog {
    private final AppCompatActivity activity;
    private DigitalStudyExtendedConsentDialog(AppCompatActivity activity){this.activity=activity;}

    static void show(AppCompatActivity a,String student,String recipient,List<String> verified,List<String> initial,
                     Consumer<List<String>> confirmed){
        new DigitalStudyExtendedConsentDialog(a).render(student,recipient,verified,initial,confirmed);
    }
    private void render(String student,String recipient,List<String> verified,List<String> initial,Consumer<List<String>> confirmed){
        LinearLayout root=column();root.setPadding(dp(14),dp(13),dp(14),dp(10));
        LinearLayout heading=row();ImageView logo=new ImageView(activity);logo.setImageResource(R.drawable.brand_family_hub);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);logo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        heading.addView(logo,new LinearLayout.LayoutParams(dp(40),dp(40)));
        LinearLayout titles=column();titles.setPadding(dp(10),0,0,0);
        titles.addView(text("Automatic Digital Study Sync",16,true,R.color.ss_text_primary));
        titles.addView(text("Confirm extended sharing · Local test",11,false,R.color.ss_text_secondary));
        heading.addView(titles,new LinearLayout.LayoutParams(0,-2,1));add(root,heading,0);
        LinearLayout identity=column();identity.setPadding(dp(10),dp(8),dp(10),dp(8));identity.setBackground(shape(R.color.ss_surface_soft,R.color.ss_outline,12));
        identity.addView(text(student,13,true,R.color.ss_text_primary));
        identity.addView(text("Recipient: "+recipient,12,false,R.color.ss_text_secondary));
        identity.addView(text("✓ Verified requester · Approved pairing",11,true,R.color.ss_primary));
        add(root,identity,9);
        add(root,text("Select categories to sync automatically",13,true,R.color.ss_text_primary),12);
        MaterialCheckBox curriculum=tile(root,"Curriculum & books","Subjects, books and school details",R.drawable.ic_study_book,
                0xfff3eafd,0xff7951a4,verified.contains("curriculum"),initial.contains("curriculum"));
        MaterialCheckBox content=tile(root,"Digital chapter text & OCR","Requires curriculum permission",R.drawable.ic_study_note,
                0xffe4f4f5,0xff187c80,verified.contains("curriculum")&&verified.contains("digital_content"),initial.contains("digital_content"));
        MaterialCheckBox quiz=tile(root,"Verified quiz history","Only identity-bound practice results",R.drawable.ic_study_check,
                0xfffff1d9,0xffa96d10,verified.contains("quiz_results"),initial.contains("quiz_results"));
        MaterialCheckBox smart=tile(root,"Smart Exam results","Separate opt-in · verified exam summaries",R.drawable.ic_study_chart,
                0xffe8eef6,0xff566273,verified.contains("quiz_results"),false);
        LinearLayout warning=column();warning.setPadding(dp(9),dp(8),dp(9),dp(8));warning.setBackground(shape(R.color.ss_yellow_soft,R.color.ss_yellow_border,10));
        warning.addView(text("Local digital test only",12,true,R.color.ss_warning));
        warning.addView(text("Use synthetic data only. No records, scanned PDFs, images or file paths will be uploaded. Pause or disconnect anytime. Automatic capture stages digital records privately on this phone.",11,false,R.color.ss_warning));
        add(root,warning,9);
        ScrollView scroll=new ScrollView(activity);scroll.setFillViewport(false);scroll.addView(root,new ScrollView.LayoutParams(-1,-2));
        LinearLayout entire=column();entire.setBackground(shape(R.color.ss_surface,R.color.ss_outline,22));
        entire.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout actions=row();actions.setPadding(dp(14),dp(5),dp(14),dp(13));
        MaterialButton cancel=button("Cancel",false),start=button("Confirm & stage test",true);
        actions.addView(cancel,new LinearLayout.LayoutParams(0,dp(46),1));
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(0,dp(46),1.55f);sp.setMarginStart(dp(8));actions.addView(start,sp);
        entire.addView(actions,new LinearLayout.LayoutParams(-1,-2));
        AlertDialog dialog=new MaterialAlertDialogBuilder(activity).setView(entire).create();
        int maxHeight=Math.min(dp(600),(int)(activity.getResources().getDisplayMetrics().heightPixels*0.82));
        entire.setLayoutParams(new android.widget.FrameLayout.LayoutParams(-1,maxHeight));
        Runnable update=()->{
            if(!curriculum.isChecked()&&content.isChecked())content.setChecked(false);
            content.setEnabled(curriculum.isChecked()&&verified.contains("digital_content"));
            start.setEnabled(curriculum.isChecked()||quiz.isChecked()||smart.isChecked());
        };
        curriculum.setOnCheckedChangeListener((button,checked)->update.run());
        content.setOnCheckedChangeListener((button,checked)->update.run());
        quiz.setOnCheckedChangeListener((button,checked)->update.run());
        smart.setOnCheckedChangeListener((button,checked)->update.run());
        cancel.setOnClickListener(v->dialog.dismiss());
        start.setOnClickListener(v->{
            List<String> selected=new ArrayList<>();
            if(curriculum.isChecked())selected.add("curriculum");
            if(content.isChecked())selected.add("digital_content");
            if(quiz.isChecked())selected.add("quiz_results");
            if(smart.isChecked())selected.add(DigitalStudyPublicationPolicy.SMART_EXAM);
            if(selected.isEmpty())return;dialog.dismiss();confirmed.accept(selected);
        });
        update.run();dialog.show();
        if(dialog.getWindow()!=null)dialog.getWindow().setLayout(
                Math.min(dp(366),activity.getResources().getDisplayMetrics().widthPixels-dp(24)),maxHeight);
    }
    private MaterialCheckBox tile(LinearLayout root,String title,String subtitle,int icon,int fill,int ink,boolean enabled,boolean checked){
        LinearLayout tile=row();tile.setPadding(dp(8),dp(5),dp(6),dp(5));tile.setMinimumHeight(dp(48));
        tile.setBackground(shape(enabled?R.color.ss_surface:R.color.ss_surface_soft,R.color.ss_outline,11));
        ImageView glyph=new ImageView(activity);glyph.setImageResource(icon);glyph.setImageTintList(ColorStateList.valueOf(ink));
        GradientDrawable bg=new GradientDrawable();bg.setColor(fill);bg.setCornerRadius(dp(8));glyph.setBackground(bg);glyph.setPadding(dp(5),dp(5),dp(5),dp(5));
        glyph.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);tile.addView(glyph,new LinearLayout.LayoutParams(dp(30),dp(30)));
        LinearLayout labels=column();labels.setPadding(dp(8),0,0,0);labels.addView(text(title,13,true,R.color.ss_text_primary));
        labels.addView(text(subtitle,11,false,R.color.ss_text_secondary));tile.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        MaterialCheckBox checkbox=new MaterialCheckBox(activity);checkbox.setContentDescription(title);checkbox.setMinWidth(0);checkbox.setMinHeight(dp(44));
        checkbox.setButtonTintList(ColorStateList.valueOf(activity.getColor(R.color.ss_primary)));checkbox.setEnabled(enabled);checkbox.setChecked(enabled&&checked);
        tile.addView(checkbox,new LinearLayout.LayoutParams(dp(44),dp(44)));tile.setOnClickListener(v->{if(checkbox.isEnabled())checkbox.toggle();});add(root,tile,5);return checkbox;
    }
    private MaterialButton button(String label,boolean primary){MaterialButton b=new MaterialButton(activity);b.setText(label);b.setAllCaps(false);b.setTextSize(13);b.setMinWidth(0);b.setInsetTop(0);b.setInsetBottom(0);b.setCornerRadius(dp(13));b.setBackgroundTintList(ColorStateList.valueOf(activity.getColor(primary?R.color.ss_primary:R.color.ss_blue_soft)));b.setTextColor(activity.getColor(primary?R.color.ss_on_primary:R.color.ss_primary));return b;}
    private GradientDrawable shape(int fill,int border,int radius){GradientDrawable d=new GradientDrawable();d.setColor(activity.getColor(fill));d.setStroke(dp(1),activity.getColor(border));d.setCornerRadius(dp(radius));return d;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(activity);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(activity);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private int dp(int n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size,boolean bold,int color){TextView t=new TextView(activity);t.setText(s);t.setTextSize(size);t.setTextColor(activity.getColor(color));if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private void add(LinearLayout target,View v,int gap){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(gap);target.addView(v,lp);}
}
