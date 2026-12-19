package com.tridev.studysaathi.ui.widget;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Window;
import android.view.WindowManager;
import com.tridev.studysaathi.R;

/** Compact, checked, scrollable Study Saathi selector. Options keep their original index. */
public final class StudyChoiceDialog {
    public static final int CORNER_DP=14, ROW_DP=48, GAP_DP=4, MAX_LIST_DP=360;
    private StudyChoiceDialog(){}
    public static void show(Activity activity,String title,String[] options,int selected,
                            android.content.DialogInterface.OnClickListener listener) {
        if(activity.isFinishing()||activity.isDestroyed()||options.length==0)return;
        LinearLayout rows=new LinearLayout(activity); rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(dp(activity,16),dp(activity,4),dp(activity,16),dp(activity,4));
        ScrollView scroll=new ScrollView(activity);
        int maxHeight=Math.min(dp(activity,MAX_LIST_DP),Math.round(activity.getResources().getDisplayMetrics().heightPixels*.48f));
        scroll.addView(rows,new ScrollView.LayoutParams(-1,-2));
        // Own dialog window and layout: no Material AlertDialog title inflation or Activity back callback.
        Dialog dialog=new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);
        LinearLayout body=new LinearLayout(activity);body.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable surface=new GradientDrawable();surface.setColor(activity.getColor(R.color.ss_surface));
        surface.setCornerRadius(dp(activity,20));body.setBackground(surface);
        body.setPadding(0,dp(activity,16),0,dp(activity,12));
        TextView heading=new TextView(activity);heading.setText(title);heading.setTextSize(20);
        heading.setTextColor(activity.getColor(R.color.ss_text_primary));heading.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        heading.setPadding(dp(activity,16),0,dp(activity,16),dp(activity,12));
        body.addView(heading,new LinearLayout.LayoutParams(-1,-2));
        body.addView(scroll,new LinearLayout.LayoutParams(-1,Math.min(maxHeight,dp(activity,options.length*(ROW_DP+GAP_DP)+8))));
        com.google.android.material.button.MaterialButton cancel=new com.google.android.material.button.MaterialButton(activity,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        cancel.setText("Cancel");cancel.setAllCaps(false);cancel.setTextColor(activity.getColor(R.color.ss_primary));
        cancel.setCornerRadius(dp(activity,16));cancel.setStrokeColor(ColorStateList.valueOf(activity.getColor(R.color.ss_outline)));
        cancel.setOnClickListener(v->dialog.dismiss());
        LinearLayout.LayoutParams footer=new LinearLayout.LayoutParams(-2,-2);footer.gravity=Gravity.END;footer.setMarginEnd(dp(activity,16));footer.topMargin=dp(activity,8);
        body.addView(cancel,footer);dialog.setContentView(body);
        for(int i=0;i<options.length;i++){
            final int index=i; boolean active=i==selected;
            LinearLayout row=new LinearLayout(activity); row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL); row.setMinimumHeight(dp(activity,ROW_DP));
            row.setPadding(dp(activity,12),dp(activity,8),dp(activity,12),dp(activity,8));
            GradientDrawable shape=new GradientDrawable();shape.setCornerRadius(dp(activity,CORNER_DP));
            shape.setColor(activity.getColor(active?R.color.ss_blue_soft:R.color.ss_surface_soft));
            shape.setStroke(dp(activity,1),activity.getColor(active?R.color.ss_blue_border:R.color.ss_outline));
            row.setBackground(new RippleDrawable(ColorStateList.valueOf(activity.getColor(R.color.ss_blue_border)),shape,null));
            TextView label=new TextView(activity);label.setText(options[i]);label.setTextSize(15);
            label.setTextColor(activity.getColor(active?R.color.ss_primary_dark:R.color.ss_text_primary));
            if(active)label.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
            row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            TextView check=new TextView(activity);check.setText(active?"✓":"");check.setTextSize(18);
            check.setTextColor(activity.getColor(R.color.ss_primary));row.addView(check);
            row.setFocusable(true);row.setContentDescription(options[i]+(active?", selected":""));
            row.setOnClickListener(v->{if(!dialog.isShowing())return;dialog.dismiss();if(!activity.isFinishing()&&!activity.isDestroyed())listener.onClick(dialog,index);});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(activity,GAP_DP);rows.addView(row,lp);
        }
        if(activity.isFinishing()||activity.isDestroyed())return;
        Window window=dialog.getWindow();
        if(window!=null){window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);window.setDimAmount(.38f);}
        dialog.show();
        if(window!=null)window.setLayout(Math.min(dp(activity,420),activity.getResources().getDisplayMetrics().widthPixels-dp(activity,56)),-2);
        if(selected>=0&&selected<options.length)scroll.post(()->{View row=rows.getChildAt(selected);if(dialog.isShowing()&&row!=null)scroll.smoothScrollTo(0,row.getTop());});
    }
    private static int dp(Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
}
