package com.tridev.studysaathi.ui.widget;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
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
        FrameLayout body=new FrameLayout(activity);
        body.addView(scroll,new FrameLayout.LayoutParams(-1,Math.min(maxHeight,dp(activity,options.length*(ROW_DP+GAP_DP)+8))));
        AlertDialog dialog=new MaterialAlertDialogBuilder(activity).setTitle(title).setView(body)
                .setNegativeButton("Cancel",null).create();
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
            row.setOnClickListener(v->{dialog.dismiss();listener.onClick(dialog,index);});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(activity,GAP_DP);rows.addView(row,lp);
        }
        dialog.show();
        if(selected>=0&&selected<options.length)scroll.post(()->scroll.smoothScrollTo(0,rows.getChildAt(selected).getTop()));
    }
    private static int dp(Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
}
