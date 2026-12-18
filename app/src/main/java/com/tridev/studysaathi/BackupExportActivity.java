package com.tridev.studysaathi;

import android.content.SharedPreferences;
import android.content.Intent;
import android.widget.*;
import com.tridev.studysaathi.backup.BackupSchedule;
import com.tridev.studysaathi.backup.BackupAssetPolicy;
import android.accounts.AccountManager;
import com.google.android.gms.common.AccountPicker;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import com.google.android.gms.auth.api.identity.Identity;
import com.google.android.gms.auth.api.identity.AuthorizationResult;
import com.google.firebase.auth.FirebaseUser;
import com.tridev.studysaathi.backup.DriveAutoBackup;
import com.tridev.studysaathi.cloud.CloudBackupPayloadBuilder;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.snackbar.Snackbar;
import com.tridev.studysaathi.backup.BackupDatabaseTablePolicy;
import com.tridev.studysaathi.data.local.database.StudySaathiDatabase;
import com.tridev.studysaathi.databinding.ActivityBackupExportBinding;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import com.tridev.studysaathi.backup.BackupArchive;
import com.tridev.studysaathi.backup.BackupIntegrity;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class BackupExportActivity
        extends AppCompatActivity {

    private static final String BACKUP_FORMAT =
            "study_saathi_backup";

    private static final int BACKUP_FORMAT_VERSION = 1;
    private static final int DATABASE_SCHEMA_VERSION =
            BackupDatabaseTablePolicy.CURRENT_SCHEMA_VERSION;

    private static final String BACKUP_STATE_PREFERENCES =
            "study_saathi_backup_state";

    private static final String KEY_LAST_BACKUP_AT =
            "last_backup_at";

    private ActivityBackupExportBinding binding;

    private StudySaathiDatabase database;

    private ActivityResultLauncher<String>
            createBackupDocumentLauncher;

    private boolean operationInProgress;
    private ActivityResultLauncher<IntentSenderRequest> driveConsent;
    private String pendingDriveUid="", pendingDriveEmail="";
    private ActivityResultLauncher<android.content.Intent> driveAccountPicker;
    private boolean updatingDrive, updatingDestinations, pendingDriveAuto, pendingLocalAuto, pendingLocalNow;
    private ActivityResultLauncher<Uri> localFolderPicker;
    private final SharedPreferences.OnSharedPreferenceChangeListener destinationListener=(prefs,key)->runOnUiThread(this::refreshDestinations);
    private String currentUid(){com.google.firebase.auth.FirebaseUser u=com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();return u==null?"":u.getUid();}
    private SharedPreferences schedule(String type){return BackupSchedule.prefs(this,type);}
    private void refreshDestinations(){
        if(binding==null)return;
        updatingDestinations=true;
        for(String type:new String[]{"local","cloud"}){
            SharedPreferences p=schedule(type);
            boolean same=currentUid().equals(p.getString("uid",""));
            boolean enabled=same&&p.getBoolean("enabled",false);
            (type.equals("local")?binding.switchLocalAuto:binding.switchCloudAuto).setChecked(enabled);
            String info=same?p.getString("status",type.equals("local")?"Choose a device folder":"Study Saathi cloud account"):"Account changed · configure backup";
            long last=same?p.getLong("last_success",0):0;
            if(last>0)info+=" · "+java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(last));
            if(enabled)info+=" · "+BackupSchedule.frequency(p)+" "+String.format(Locale.US,"%02d:%02d",BackupSchedule.hour(p),BackupSchedule.minute(p));
            if(type.equals("local"))binding.textLastBackup.setText(info);
            else binding.textCloudStatus.setText(info);
        }
        updatingDestinations=false;
    }
    private boolean verifyCloud(){
        if(DriveAutoBackup.currentUser()!=null)return true;
        Snackbar.make(binding.getRoot(),"Sign in to a verified Study Saathi account first.",Snackbar.LENGTH_LONG).show();return false;
    }
    private void chooseLocalFolder(boolean auto,boolean now){
        pendingLocalAuto=auto;pendingLocalNow=now;localFolderPicker.launch(null);
    }
    private void setDestinationAuto(String type,boolean enabled){
        SharedPreferences p=schedule(type);
        if(enabled){
            if(type.equals("cloud")&&!verifyCloud()){refreshDestinations();return;}
            if(type.equals("local")&&(p.getString("folder","").isEmpty()||!currentUid().equals(p.getString("uid","")))){chooseLocalFolder(true,false);refreshDestinations();return;}
            if(type.equals("cloud")){
                refreshDestinations();
                new MaterialAlertDialogBuilder(this).setTitle("Enable cloud auto backup?")
                    .setMessage("Automatic uploads replace the latest regular cloud backup. Password-protected backups are not overwritten. Cloud limits still apply.")
                    .setNegativeButton(android.R.string.cancel,null)
                    .setPositiveButton("Enable",(d,w)->saveAuto(type,true)).show();return;
            }
        }
        saveAuto(type,enabled);
    }
    private void saveAuto(String type,boolean enabled){
        SharedPreferences.Editor editor=schedule(type).edit().putBoolean("enabled",enabled);if(enabled)editor.putString("uid",currentUid());editor.apply();
        BackupSchedule.schedule(this,type);refreshDestinations();
    }
    private void backupLocalNow(){
        SharedPreferences p=schedule("local");
        if(p.getString("folder","").isEmpty()||!currentUid().equals(p.getString("uid",""))){chooseLocalFolder(false,true);return;}
        BackupSchedule.now(this,"local");Snackbar.make(binding.getRoot(),"Local backup queued",Snackbar.LENGTH_SHORT).show();
    }
    private void openRestore(String source){
        Intent i=new Intent(this,BackupRestoreActivity.class);i.putExtra("backup_source",source);startActivity(i);
    }
    private void openCloud(String action){
        Intent i=new Intent(this,CloudAccountActivity.class);i.putExtra("backup_action",action);startActivity(i);
    }
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private TextView fieldLabel(String label){TextView v=new TextView(this);v.setText(label);v.setTextColor(getColor(R.color.ss_text_primary));v.setTextSize(13);return v;}
    private androidx.appcompat.widget.SwitchCompat settingSwitch(String text,boolean value){
        androidx.appcompat.widget.SwitchCompat v=new androidx.appcompat.widget.SwitchCompat(this);
        v.setText(text);v.setTextSize(13);v.setMinHeight(dp(48));v.setSwitchMinWidth(dp(44));
        v.setThumbResource(R.drawable.backup_switch_thumb);v.setTrackResource(R.drawable.backup_switch_track);v.setChecked(value);return v;
    }
    private android.graphics.drawable.GradientDrawable backupShape(int fill,int stroke,int radius){
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
        bg.setColor(fill);bg.setCornerRadius(dp(radius));
        if(stroke!=0)bg.setStroke(dp(1),stroke);
        return bg;
    }
    private TextView backupField(String value){
        TextView field=new TextView(this);field.setText(value);field.setTextSize(15);
        field.setTextColor(getColor(R.color.ss_text_primary));field.setGravity(android.view.Gravity.CENTER_VERTICAL);
        field.setSingleLine(true);field.setPadding(dp(14),dp(8),dp(14),dp(8));field.setMinHeight(dp(48));
        field.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));
        field.setAutoSizeTextTypeUniformWithConfiguration(12,15,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        field.setBackground(backupShape(getColor(R.color.ss_blue_soft),getColor(R.color.ss_blue_border),12));
        android.graphics.drawable.Drawable arrow=new android.graphics.drawable.Drawable(){
            private final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override public void draw(android.graphics.Canvas canvas){
                android.graphics.Rect b=getBounds();paint.setColor(getColor(R.color.ss_primary));paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(dp(2));paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);paint.setStrokeJoin(android.graphics.Paint.Join.ROUND);
                android.graphics.Path path=new android.graphics.Path();
                path.moveTo(b.left+b.width()*.20f,b.top+b.height()*.35f);
                path.lineTo(b.exactCenterX(),b.top+b.height()*.65f);
                path.lineTo(b.left+b.width()*.80f,b.top+b.height()*.35f);canvas.drawPath(path,paint);
            }
            @Override public void setAlpha(int alpha){paint.setAlpha(alpha);}
            @Override public void setColorFilter(android.graphics.ColorFilter filter){paint.setColorFilter(filter);}
            @Override public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
        };
        arrow.setBounds(0,0,dp(18),dp(18));field.setCompoundDrawables(null,null,arrow,null);
        field.setFocusable(true);field.setClickable(true);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(48));lp.topMargin=dp(5);lp.bottomMargin=dp(8);field.setLayoutParams(lp);
        return field;
    }
    private void backupOptions(TextView anchor,String[] options,java.util.function.IntConsumer selected){
        LinearLayout list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);list.setPadding(dp(5),dp(5),dp(5),dp(5));
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(list);
        PopupWindow popup=new PopupWindow(scroll,anchor.getWidth(),Math.min(dp(280),dp(48*options.length+10)),true);
        popup.setBackgroundDrawable(backupShape(getColor(R.color.ss_surface),getColor(R.color.ss_outline),14));
        popup.setElevation(dp(8));popup.setOutsideTouchable(true);popup.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
        for(int i=0;i<options.length;i++){
            final int index=i;boolean active=options[i].contentEquals(anchor.getText());
            TextView row=new TextView(this);row.setText(options[i]+(active?"   ✓":""));row.setTextSize(15);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);row.setPadding(dp(12),0,dp(12),0);row.setSingleLine(true);
            row.setTextColor(getColor(active?R.color.ss_primary:R.color.ss_text_primary));
            if(active)row.setBackground(backupShape(getColor(R.color.ss_blue_soft),0,9));
            list.addView(row,new LinearLayout.LayoutParams(-1,dp(48)));
            row.setFocusable(true);row.setOnClickListener(v->{anchor.setText(options[index]);popup.dismiss();selected.accept(index);});
        }
        popup.showAsDropDown(anchor,0,dp(3));
    }
    private NumberPicker backupWheel(int min,int max,int value,String[] labels){
        NumberPicker picker=new NumberPicker(this);picker.setMinValue(min);picker.setMaxValue(max);
        if(labels!=null)picker.setDisplayedValues(labels);
        picker.setValue(Math.max(min,Math.min(max,value)));picker.setWrapSelectorWheel(max-min>2);
        picker.setDescendantFocusability(android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        if(android.os.Build.VERSION.SDK_INT>=29){
            picker.setTextColor(getColor(R.color.ss_primary_dark));
            picker.setTextSize(dp(24));picker.setSelectionDividerHeight(0);
        }
        for(int i=0;i<picker.getChildCount();i++)if(picker.getChildAt(i) instanceof EditText){
            EditText input=(EditText)picker.getChildAt(i);input.setFocusable(false);input.setCursorVisible(false);
            input.setShowSoftInputOnFocus(false);input.setTextColor(getColor(R.color.ss_primary_dark));
        }
        return picker;
    }
    private androidx.appcompat.widget.AppCompatButton backupAction(String label,boolean primary){
        androidx.appcompat.widget.AppCompatButton button=new androidx.appcompat.widget.AppCompatButton(this);
        button.setAllCaps(false);button.setText(label);button.setTextSize(14);
        button.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);
        button.setTextColor(getColor(primary?R.color.ss_on_primary:R.color.ss_primary));
        button.setSingleLine(true);button.setMinWidth(0);button.setMinimumWidth(0);
        button.setBackgroundTintList(null);button.setSupportBackgroundTintList(null);
        button.setBackground(backupShape(getColor(primary?R.color.ss_primary:R.color.ss_blue_soft),0,12));
        button.setPadding(dp(8),0,dp(8),0);
        return button;
    }
    private void backupActions(LinearLayout body,androidx.appcompat.app.AlertDialog dialog,String positive,Runnable onSave){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams=new LinearLayout.LayoutParams(-1,dp(48));rowParams.topMargin=dp(12);
        androidx.appcompat.widget.AppCompatButton cancel=backupAction("Cancel",false),save=backupAction(positive,true);
        LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,-1,1);left.rightMargin=dp(5);
        LinearLayout.LayoutParams right=new LinearLayout.LayoutParams(0,-1,1);right.leftMargin=dp(5);
        row.addView(cancel,left);row.addView(save,right);body.addView(row,rowParams);
        cancel.setOnClickListener(v->dialog.dismiss());save.setOnClickListener(v->onSave.run());
    }
    private String backupTime(int hour,int minute){
        return String.format(Locale.US,"%02d:%02d %s",hour%12==0?12:hour%12,minute,hour<12?"AM":"PM");
    }
    private void selectBackupTime(int[] time,Runnable changed){
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(16),dp(4),dp(16),dp(16));
        TextView hint=fieldLabel("Scroll to select time");hint.setGravity(android.view.Gravity.CENTER);body.addView(hint);
        LinearLayout headings=new LinearLayout(this);
        for(String label:new String[]{"Hour","Minute","AM / PM"}){
            TextView title=fieldLabel(label);title.setGravity(android.view.Gravity.CENTER);
            headings.addView(title,new LinearLayout.LayoutParams(0,dp(32),1));
        }
        body.addView(headings);
        String[] hours=new String[12],minutes=new String[60];
        for(int i=0;i<12;i++)hours[i]=String.format(Locale.US,"%02d",i+1);
        for(int i=0;i<60;i++)minutes[i]=String.format(Locale.US,"%02d",i);
        NumberPicker hour=backupWheel(1,12,time[0]%12==0?12:time[0]%12,hours);
        NumberPicker minute=backupWheel(0,59,time[1],minutes);
        NumberPicker period=backupWheel(0,1,time[0]/12,new String[]{"AM","PM"});
        hour.setContentDescription("Hour");minute.setContentDescription("Minute");period.setContentDescription("AM or PM");
        FrameLayout wheelFrame=new FrameLayout(this);
        View band=new View(this);band.setBackground(backupShape(getColor(R.color.ss_blue_soft),getColor(R.color.ss_blue_border),12));
        wheelFrame.addView(band,new FrameLayout.LayoutParams(-1,dp(48),android.view.Gravity.CENTER));
        LinearLayout wheels=new LinearLayout(this);
        for(NumberPicker picker:new NumberPicker[]{hour,minute,period})wheels.addView(picker,new LinearLayout.LayoutParams(0,-1,1));
        wheelFrame.addView(wheels,new FrameLayout.LayoutParams(-1,-1));body.addView(wheelFrame,new LinearLayout.LayoutParams(-1,dp(156)));
        androidx.appcompat.app.AlertDialog dialog=new MaterialAlertDialogBuilder(this).setTitle("Select backup time").setView(body).create();
        backupActions(body,dialog,"Set time",()->{
            time[0]=hour.getValue()%12+period.getValue()*12;time[1]=minute.getValue();changed.run();dialog.dismiss();
        });dialog.show();
    }
    private void showSchedule(String type){
        SharedPreferences p=schedule(type);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(8),dp(18),dp(16));
        String[] frequencies={"Daily","Weekly","Monthly","Custom"};
        String[] weekdays={"Monday","Tuesday","Wednesday","Thursday","Friday","Saturday","Sunday"};
        String[] dates=new String[31];for(int i=0;i<dates.length;i++)dates[i]=String.valueOf(i+1);
        java.time.LocalDate today=java.time.LocalDate.now();
        long lastAuto=p.getLong("last_auto",0);
        java.time.LocalDate previous=lastAuto==0?today:Instant.ofEpochMilli(lastAuto).atZone(ZoneId.systemDefault()).toLocalDate();
        int[] weekday={Math.max(1,Math.min(7,p.getInt("weekday",previous.getDayOfWeek().getValue())))};
        int[] monthday={Math.max(1,Math.min(31,p.getInt("monthday",previous.getDayOfMonth())))};
        int[] interval={Math.max(1,Math.min(365,p.getInt("custom_days",2)))};
        LinearLayout scheduleRow=new LinearLayout(this);scheduleRow.setOrientation(LinearLayout.HORIZONTAL);
        scheduleRow.setGravity(android.view.Gravity.TOP);scheduleRow.setBaselineAligned(false);
        LinearLayout frequencyColumn=new LinearLayout(this);frequencyColumn.setOrientation(LinearLayout.VERTICAL);
        frequencyColumn.addView(fieldLabel("Frequency"));
        TextView freq=backupField(BackupSchedule.frequency(p));frequencyColumn.addView(freq);
        LinearLayout timeColumn=new LinearLayout(this);timeColumn.setOrientation(LinearLayout.VERTICAL);
        timeColumn.addView(fieldLabel("Backup time"));
        int[] time={BackupSchedule.hour(p),BackupSchedule.minute(p)};
        TextView timeButton=backupField(backupTime(time[0],time[1]));
        android.graphics.drawable.Drawable clock=getDrawable(android.R.drawable.ic_menu_recent_history);
        if(clock!=null){clock=clock.mutate();clock.setTint(getColor(R.color.ss_primary));clock.setBounds(0,0,dp(18),dp(18));}
        // A clock is enough affordance for the time field; removing its second icon avoids clipping.
        timeButton.setCompoundDrawables(clock,null,null,null);timeButton.setCompoundDrawablePadding(dp(6));
        timeButton.setOnClickListener(v->selectBackupTime(time,()->timeButton.setText(backupTime(time[0],time[1]))));
        timeColumn.addView(timeButton);
        LinearLayout.LayoutParams leftField=new LinearLayout.LayoutParams(0,-2,1);leftField.rightMargin=dp(5);
        LinearLayout.LayoutParams rightField=new LinearLayout.LayoutParams(0,-2,1);rightField.leftMargin=dp(5);
        scheduleRow.addView(frequencyColumn,leftField);scheduleRow.addView(timeColumn,rightField);
        panel.addView(scheduleRow,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout dayRow=new LinearLayout(this);dayRow.setOrientation(LinearLayout.VERTICAL);
        TextView dayLabel=fieldLabel("Backup day");dayRow.addView(dayLabel);
        TextView day=backupField(weekdays[weekday[0]-1]);dayRow.addView(day);panel.addView(dayRow);
        Runnable updateDay=()->{
            String mode=freq.getText().toString();
            dayRow.setVisibility("Daily".equals(mode)?View.GONE:View.VISIBLE);
            if("Weekly".equals(mode)){dayLabel.setText("Backup day");day.setText(weekdays[weekday[0]-1]);}
            else if("Monthly".equals(mode)){dayLabel.setText("Backup date");day.setText(dates[monthday[0]-1]);}
            else if("Custom".equals(mode)){dayLabel.setText("Interval in days");day.setText(String.valueOf(interval[0]));}
        };
        freq.setOnClickListener(v->backupOptions(freq,frequencies,i->updateDay.run()));
        day.setOnClickListener(v->{
            String mode=freq.getText().toString();
            if("Weekly".equals(mode))backupOptions(day,weekdays,i->weekday[0]=i+1);
            else if("Monthly".equals(mode))backupOptions(day,dates,i->monthday[0]=i+1);
            else if("Custom".equals(mode)){
                NumberPicker wheel=backupWheel(1,365,interval[0],null);
                LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
                content.setPadding(dp(18),dp(4),dp(18),dp(16));
                content.addView(wheel,new LinearLayout.LayoutParams(-1,dp(156)));
                androidx.appcompat.app.AlertDialog custom=new MaterialAlertDialogBuilder(this).setTitle("Interval in days").setView(content).create();
                backupActions(content,custom,"Set interval",()->{interval[0]=wheel.getValue();updateDay.run();custom.dismiss();});custom.show();
            }
        });updateDay.run();
        androidx.appcompat.widget.SwitchCompat wifi=settingSwitch("Wi-Fi only",p.getBoolean("wifi",false)), charging=settingSwitch("While charging",p.getBoolean("charging",false)),battery=settingSwitch("Battery not low",p.getBoolean("battery",true));
        panel.addView(wifi);panel.addView(charging);panel.addView(battery);
        TextView explanation=fieldLabel("Runs at or after the selected time when Android and conditions permit.");panel.addView(explanation);
        panel.addView(fieldLabel("Keep latest verified backup · old managed backup removed only after successful verification."));
        com.google.android.material.button.MaterialButton history=new com.google.android.material.button.MaterialButton(this);
        history.setText("Last backup status");history.setOnClickListener(v->{
            SharedPreferences state=type.equals("drive")?DriveAutoBackup.preferences(this):p;
            boolean same=type.equals("drive")?DriveAutoBackup.configured(this):currentUid().equals(p.getString("uid",""));
            long last=same?state.getLong("last_success",0):0;
            new MaterialAlertDialogBuilder(this).setTitle("Last backup")
                .setMessage(last==0?"No verified backup on this device yet.":java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(last))+"\n"+state.getString("status","Completed"))
                .setPositiveButton("Close",null).show();
        });panel.addView(history);
        if(type.equals("local")){
            com.google.android.material.button.MaterialButton folder=new com.google.android.material.button.MaterialButton(this);folder.setText("Choose device folder");folder.setOnClickListener(v->chooseLocalFolder(false,false));panel.addView(folder);
        }
        if(type.equals("drive")){
            com.google.android.material.button.MaterialButton account=new com.google.android.material.button.MaterialButton(this);account.setText("Choose Google account");account.setOnClickListener(v->{pendingDriveAuto=DriveAutoBackup.enabled(this);chooseDriveAccount();});panel.addView(account);
        }
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        String name=type.equals("local")?"Local":type.equals("drive")?"Google Drive":"Cloud";
        androidx.appcompat.app.AlertDialog dialog=new MaterialAlertDialogBuilder(this).setTitle(name+" Backup Settings").setView(scroll).create();
        backupActions(panel,dialog,"Save settings",()->{
                String mode=freq.getText().toString();
                SharedPreferences.Editor edit=p.edit().putString("frequency",mode).putInt("custom_days",interval[0])
                    .putInt("hour",time[0]).putInt("minute",time[1]).putBoolean("wifi",wifi.isChecked())
                    .putBoolean("charging",charging.isChecked()).putBoolean("battery",battery.isChecked());
                if("Weekly".equals(mode)||"Monthly".equals(mode)){
                    if(!mode.equals(BackupSchedule.frequency(p))||!p.contains("calendar_start")||
                        ("Weekly".equals(mode)&&weekday[0]!=p.getInt("weekday",0))||
                        ("Monthly".equals(mode)&&monthday[0]!=p.getInt("monthday",0))){
                        java.time.ZonedDateTime now=java.time.ZonedDateTime.now();
                        java.time.LocalDate first=now.toLocalDate();
                        if(!first.atTime(time[0],time[1]).atZone(now.getZone()).isAfter(now))first=first.plusDays(1);
                        edit.putLong("calendar_start",com.tridev.studysaathi.backup.BackupTiming.calendarDate(mode,weekday[0],monthday[0],first).toEpochDay());
                    }
                }else edit.remove("calendar_start");
                edit.putInt("weekday",weekday[0]).putInt("monthday",monthday[0]).apply();
                if(type.equals("drive"))DriveAutoBackup.reschedule(this);else BackupSchedule.schedule(this,type);
                refreshDestinations();showDriveState();dialog.dismiss();
        });dialog.show();
    }
    private void setupDestinations(Bundle state){
        if(state!=null){pendingDriveAuto=state.getBoolean("pendingDriveAuto");pendingLocalAuto=state.getBoolean("pendingLocalAuto");pendingLocalNow=state.getBoolean("pendingLocalNow");}
        localFolderPicker=registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(),uri->{
            if(uri==null){pendingLocalAuto=false;pendingLocalNow=false;refreshDestinations();return;}
            if(!"com.android.externalstorage.documents".equals(uri.getAuthority())){Snackbar.make(binding.getRoot(),"Select a device storage folder, not a cloud provider.",Snackbar.LENGTH_LONG).show();refreshDestinations();return;}
            try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                SharedPreferences p=schedule("local");boolean enabled=pendingLocalAuto||(currentUid().equals(p.getString("uid",""))&&p.getBoolean("enabled",false));
                p.edit().putString("folder",uri.toString()).putString("uid",currentUid()).putBoolean("enabled",enabled).putString("status","Device folder selected").commit();
                BackupSchedule.schedule(this,"local");if(pendingLocalNow)BackupSchedule.now(this,"local");
            }catch(Exception e){Snackbar.make(binding.getRoot(),"Folder permission unavailable",Snackbar.LENGTH_LONG).show();}
            pendingLocalAuto=false;pendingLocalNow=false;refreshDestinations();
        });
        binding.switchLocalAuto.setOnCheckedChangeListener((b,v)->{if(!updatingDestinations)setDestinationAuto("local",v);});
        binding.switchCloudAuto.setOnCheckedChangeListener((b,v)->{if(!updatingDestinations)setDestinationAuto("cloud",v);});
        binding.buttonLocalSettings.setOnClickListener(v->showSchedule("local"));
        binding.buttonDriveSettings.setOnClickListener(v->showSchedule("drive"));
        binding.buttonCloudSettings.setOnClickListener(v->showSchedule("cloud"));
        binding.buttonLocalRestore.setOnClickListener(v->openRestore("Local"));
        binding.buttonDriveRestore.setOnClickListener(v->openRestore("Google Drive"));
        binding.buttonCloudNow.setOnClickListener(v->openCloud("upload"));
        binding.buttonCloudRestore.setOnClickListener(v->openCloud("restore"));
        refreshDestinations();
    }
    private final SharedPreferences.OnSharedPreferenceChangeListener driveStateListener=(prefs,key)->runOnUiThread(this::showDriveState);

    @Override protected void onStart(){
        super.onStart();
        DriveAutoBackup.preferences(this).registerOnSharedPreferenceChangeListener(driveStateListener);
        showDriveState();
        schedule("local").registerOnSharedPreferenceChangeListener(destinationListener);schedule("cloud").registerOnSharedPreferenceChangeListener(destinationListener);refreshDestinations();
    }
    @Override protected void onStop(){
        DriveAutoBackup.preferences(this).unregisterOnSharedPreferenceChangeListener(driveStateListener);
        schedule("local").unregisterOnSharedPreferenceChangeListener(destinationListener);schedule("cloud").unregisterOnSharedPreferenceChangeListener(destinationListener);super.onStop();
    }
    @Override protected void onSaveInstanceState(@NonNull Bundle out) {
        out.putBoolean("pendingDriveAuto",pendingDriveAuto);out.putBoolean("pendingLocalAuto",pendingLocalAuto);out.putBoolean("pendingLocalNow",pendingLocalNow);out.putString("pendingDriveUid",pendingDriveUid);out.putString("pendingDriveEmail",pendingDriveEmail);super.onSaveInstanceState(out);
    }
    private void showDriveState(){
        if(binding==null)return;
        boolean enabled=DriveAutoBackup.enabled(this);
        SharedPreferences prefs=DriveAutoBackup.preferences(this);
        updatingDrive=true;binding.switchDriveAuto.setChecked(enabled);updatingDrive=false;
        binding.buttonDriveBackupNow.setEnabled(DriveAutoBackup.configured(this));
        binding.buttonDriveReconnect.setVisibility(View.VISIBLE);
        binding.buttonDriveReconnect.setEnabled(pendingDriveUid.isEmpty());
        binding.buttonDriveReconnect.setText(DriveAutoBackup.configured(this)?"Change account":"Choose account");
        String detail=DriveAutoBackup.configured(this)?DriveAutoBackup.selectedEmail(this)+" · "+(enabled?BackupSchedule.frequency(schedule("drive"))+" "+String.format(Locale.US,"%02d:%02d",BackupSchedule.hour(schedule("drive")),BackupSchedule.minute(schedule("drive"))):"Manual")+"\n"+prefs.getString("status","Ready"):"Choose a Google Drive account";
        long last=prefs.getLong("last_success",0);
        if(DriveAutoBackup.configured(this)&&last>0)detail+="\nLast verified: "+java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(last))+" · "+android.text.format.Formatter.formatFileSize(this,prefs.getLong("bytes",0));
        binding.textDriveAutoStatus.setText(detail);
    }
    private void chooseDriveAccount(){
        FirebaseUser user=DriveAutoBackup.currentUser();
        if(user==null){showDriveState();Snackbar.make(binding.getRoot(),"Sign in to a verified Study Saathi account first.",Snackbar.LENGTH_LONG).show();return;}
        if(!pendingDriveUid.isEmpty())return;
        pendingDriveUid=user.getUid();pendingDriveEmail="";
        binding.switchDriveAuto.setEnabled(false);binding.buttonDriveReconnect.setEnabled(false);
        try {
            driveAccountPicker.launch(AccountPicker.newChooseAccountIntent(new AccountPicker.AccountChooserOptions.Builder()
                    .setAllowableAccountsTypes(Collections.singletonList("com.google"))
                    .setAlwaysShowAccountPicker(true)
                    .setTitleOverrideText("Choose Google Drive backup account")
                    .build()));
        } catch(Exception error){driveConsentFailed();}
    }
    private void requestDriveAuthorization(String email){
        FirebaseUser user=DriveAutoBackup.currentUser();
        if(user==null||!user.getUid().equals(pendingDriveUid)||email==null||email.trim().isEmpty()){driveConsentFailed();return;}
        pendingDriveEmail=email.trim();
        Identity.getAuthorizationClient(this).authorize(DriveAutoBackup.request(pendingDriveEmail))
            .addOnSuccessListener(result->{
                if(isFinishing()||isDestroyed())return;
                if(result.hasResolution()&&result.getPendingIntent()!=null){
                    driveConsent.launch(new IntentSenderRequest.Builder(result.getPendingIntent().getIntentSender()).build());
                }else finishDriveAuthorization(result);
            }).addOnFailureListener(error->driveConsentFailed());
    }
    private void driveConsentFailed(){
        if(isFinishing()||isDestroyed())return;
        pendingDriveUid="";pendingDriveEmail="";binding.switchDriveAuto.setEnabled(true);showDriveState();
        Snackbar.make(binding.getRoot(),"Google Drive permission was not granted. Check the Google account and Drive API setup.",Snackbar.LENGTH_LONG).show();
    }
    private void finishDriveAuthorization(AuthorizationResult result){
        if(isFinishing()||isDestroyed())return;
        FirebaseUser user=DriveAutoBackup.currentUser();
        if(user==null||!user.getUid().equals(pendingDriveUid)||pendingDriveEmail.isEmpty()||!DriveAutoBackup.granted(result)){driveConsentFailed();return;}
        DriveAutoBackup.configure(this,user,pendingDriveEmail,pendingDriveAuto);pendingDriveUid="";pendingDriveEmail="";
        binding.switchDriveAuto.setEnabled(true);showDriveState();
    }
    private void setupDriveBackup(Bundle state){
        if(state!=null){pendingDriveUid=state.getString("pendingDriveUid","");pendingDriveEmail=state.getString("pendingDriveEmail","");}
        driveAccountPicker=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),result->{
            if(result.getResultCode()!=RESULT_OK||result.getData()==null){driveConsentFailed();return;}
            String type=result.getData().getStringExtra(AccountManager.KEY_ACCOUNT_TYPE);
            String email=result.getData().getStringExtra(AccountManager.KEY_ACCOUNT_NAME);
            if(!"com.google".equals(type)||email==null||email.trim().isEmpty()){driveConsentFailed();return;}
            requestDriveAuthorization(email);
        });
        driveConsent=registerForActivityResult(new ActivityResultContracts.StartIntentSenderForResult(),result->{
            if(result.getResultCode()!=RESULT_OK||result.getData()==null){driveConsentFailed();return;}
            try{finishDriveAuthorization(Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(result.getData()));}
            catch(Exception error){driveConsentFailed();}
        });
        binding.switchDriveAuto.setOnCheckedChangeListener((button,checked)->{
            if(updatingDrive)return;
            if(checked){
                if(DriveAutoBackup.configured(this)){DriveAutoBackup.setAutomatic(this,true);showDriveState();return;}
                pendingDriveAuto=true;showDriveState();
                new MaterialAlertDialogBuilder(this).setTitle("Enable Google Drive auto backup?")
                    .setMessage("Full archives include original scans and personal study data. The previous managed ZIP is removed only after the new backup is completely verified. Backups are not password encrypted.")
                    .setNegativeButton(android.R.string.cancel,null).setPositiveButton("Choose account",(d,w)->chooseDriveAccount()).show();
            }else {DriveAutoBackup.disable(this);showDriveState();}
        });
        binding.buttonDriveBackupNow.setOnClickListener(v->{DriveAutoBackup.runNow(this);Snackbar.make(binding.getRoot(),"Backup queued. Check status here.",Snackbar.LENGTH_SHORT).show();});
        binding.buttonDriveReconnect.setOnClickListener(v->new MaterialAlertDialogBuilder(this)
            .setTitle("Choose Google Drive account")
            .setMessage("Full backups include original scans and personal study data. Select the Google account where you want to store them. Previous managed backups in this account are removed only after verification; other accounts stay untouched. ZIP backups are not password encrypted.")
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton("Choose account",(d,w)->{pendingDriveAuto=DriveAutoBackup.enabled(this);chooseDriveAccount();}).show());
        showDriveState();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding =
                ActivityBackupExportBinding.inflate(
                        getLayoutInflater()
                );

        setContentView(binding.getRoot());

        database =
                StudySaathiDatabase.getInstance(this);

        binding.buttonCreateBackup.setText("Create full backup · Local / Drive");
        setupDriveBackup(savedInstanceState);
        setupDestinations(savedInstanceState);
        setupClickListeners();
        refreshDestinations();
        loadBackupOverview();
    }

    private void registerCreateDocumentLauncher() {
        createBackupDocumentLauncher =
                registerForActivityResult(
                        new ActivityResultContracts
                                .CreateDocument(
                                "application/zip"
                        ),
                        selectedUri -> {
                            if (selectedUri == null) {
                                Snackbar.make(
                                        binding.getRoot(),
                                        R.string.backup_export_cancelled,
                                        Snackbar.LENGTH_SHORT
                                ).show();

                                return;
                            }

                            exportBackupToUri(
                                    selectedUri
                            );
                        }
                );
    }

    private void setupClickListeners() {
        binding.buttonBack.setOnClickListener(view ->
                getOnBackPressedDispatcher()
                        .onBackPressed()
        );

        binding.buttonCreateBackup.setOnClickListener(view -> {
            if (operationInProgress) {
                return;
            }

            backupLocalNow();
        });
    }

    @NonNull
    private String createBackupFileName() {
        DateTimeFormatter formatter =
                DateTimeFormatter.ofPattern(
                        "yyyyMMdd_HHmmss",
                        Locale.US
                );

        return "StudySaathi_Backup_"
                + LocalDateTime.now()
                .format(formatter)
                + ".zip";
    }

    private void loadBackupOverview() {
        showOperationState(
                true,
                false
        );

        StudySaathiDatabase
                .databaseWriteExecutor
                .execute(() -> {
                    try {
                        BackupOverview backupOverview =
                                new BackupOverview(
                                        countDatabaseRows(
                                                "student_profiles"
                                        ),
                                        countDatabaseRows(
                                                "lesson_progress"
                                        ),
                                        countDatabaseRows(
                                                "quiz_attempts"
                                        ),
                                        countDatabaseRows(
                                                "doubt_history"
                                        ),
                                        countPreferenceCategories()
                                );

                        runOnUiThread(() -> {
                            if (isFinishing()
                                    || isDestroyed()) {
                                return;
                            }

                            showBackupOverview(
                                    backupOverview
                            );

                            showOperationState(
                                    false,
                                    false
                            );
                        });

                    } catch (Exception exception) {
                        runOnUiThread(() -> {
                            if (isFinishing()
                                    || isDestroyed()) {
                                return;
                            }

                            showOperationState(
                                    false,
                                    false
                            );

                            Snackbar.make(
                                    binding.getRoot(),
                                    R.string.backup_overview_load_failed,
                                    Snackbar.LENGTH_LONG
                            ).show();
                        });
                    }
                });
    }

    private int countDatabaseRows(
            @NonNull String tableName
    ) {
        try (Cursor cursor =
                     database.getOpenHelper()
                             .getReadableDatabase()
                             .query(
                                     "SELECT COUNT(*) FROM `"
                                             + tableName
                                             + "`"
                             )) {

            if (cursor.moveToFirst()) {
                return cursor.getInt(0);
            }
        }

        return 0;
    }

    private int[] countPreferenceCategories() {
        int[] totals=new int[5];
        for(File file:getSharedPreferenceFiles()){
            String name=removeXmlExtension(file.getName());
            if(!BackupAssetPolicy.isUserPreference(name))continue;
            int count=getSharedPreferences(name,MODE_PRIVATE).getAll().size();
            int category=name.equals("study_saathi_notes_v2")||name.equals("study_saathi_chapter_notes_v1")||name.equals("study_note_draft_v2")?0:name.contains("bookmark")?1:name.contains("goal")?2:name.contains("reminder")?3:4;
            totals[category]+=count;
        }
        return totals;
    }

    private void showBackupOverview(
            @NonNull BackupOverview backupOverview
    ) {
        binding.textBackupProfiles.setText(
                String.valueOf(
                        backupOverview.profileCount
                )
        );

        binding.textBackupLessons.setText(
                String.valueOf(
                        backupOverview.lessonProgressCount
                )
        );

        binding.textBackupQuizzes.setText(
                String.valueOf(
                        backupOverview.quizAttemptCount
                )
        );

        binding.textBackupDoubts.setText(
                String.valueOf(
                        backupOverview.doubtCount
                )
        );

        binding.textBackupNotes.setText(String.valueOf(backupOverview.categories[0]));
        binding.textBackupBookmarks.setText(String.valueOf(backupOverview.categories[1]));
        binding.textBackupGoals.setText(String.valueOf(backupOverview.categories[2]));
        binding.textBackupReminders.setText(String.valueOf(backupOverview.categories[3]));
        binding.textBackupPreferenceItems.setText(String.valueOf(backupOverview.categories[4]));
    }

    private void exportBackupToUri(
            @NonNull Uri destinationUri
    ) {
        showOperationState(
                true,
                true
        );

        StudySaathiDatabase
                .databaseWriteExecutor
                .execute(() -> {
                    try {
                        JSONObject backupJson = new CloudBackupPayloadBuilder(this).buildFullSnapshot();
                        FirebaseUser owner = DriveAutoBackup.currentUser();
                        if(owner!=null)backupJson.put("owner_uid",owner.getUid());

                        writeBackupFile(
                                destinationUri,
                                backupJson
                        );

                        long backupTime =
                                System.currentTimeMillis();

                        getSharedPreferences(
                                BACKUP_STATE_PREFERENCES,
                                MODE_PRIVATE
                        )
                                .edit()
                                .putLong(
                                        KEY_LAST_BACKUP_AT,
                                        backupTime
                                )
                                .apply();

                        runOnUiThread(() -> {
                            if (isFinishing()
                                    || isDestroyed()) {
                                return;
                            }

                            showOperationState(
                                    false,
                                    false
                            );

                            showLastBackupStatus(
                                    backupTime
                            );

                            Snackbar.make(
                                    binding.getRoot(),
                                    R.string.backup_export_success,
                                    Snackbar.LENGTH_LONG
                            ).show();

                            loadBackupOverview();
                        });

                    } catch (Exception exception) {
                        runOnUiThread(() -> {
                            if (isFinishing()
                                    || isDestroyed()) {
                                return;
                            }

                            showOperationState(
                                    false,
                                    false
                            );

                            Snackbar.make(
                                    binding.getRoot(),
                                    exception.getMessage() == null ? getString(R.string.backup_export_failed) : exception.getMessage(),
                                    Snackbar.LENGTH_LONG
                            ).show();
                        });
                    }
                });
    }

    @NonNull
    private JSONObject createCompleteBackup()
            throws JSONException {

        JSONObject rootObject =
                new JSONObject();

        long createdAt =
                System.currentTimeMillis();

        rootObject.put(
                "backup_format",
                BACKUP_FORMAT
        );

        rootObject.put(
                "backup_format_version",
                BACKUP_FORMAT_VERSION
        );

        rootObject.put(
                "database_schema_version",
                DATABASE_SCHEMA_VERSION
        );

        rootObject.put(
                "created_at",
                createdAt
        );

        rootObject.put(
                "created_at_iso",
                Instant.ofEpochMilli(createdAt)
                        .toString()
        );

        rootObject.put(
                "package_name",
                getPackageName()
        );

        rootObject.put(
                "database",
                exportDatabase()
        );

        rootObject.put(
                "shared_preferences",
                exportAllSharedPreferences()
        );

        return rootObject;
    }

    @NonNull
    private JSONObject exportDatabase()
            throws JSONException {

        JSONObject databaseObject =
                new JSONObject();

        databaseObject.put(
                "database_name",
                "study_saathi_database"
        );

        databaseObject.put(
                "schema_version",
                DATABASE_SCHEMA_VERSION
        );

        JSONArray tableArray =
                new JSONArray();

        for (String tableName
                : BackupDatabaseTablePolicy.getInsertOrder(
                        DATABASE_SCHEMA_VERSION
                )) {

            tableArray.put(
                    exportDatabaseTable(
                            tableName
                    )
            );
        }

        databaseObject.put(
                "tables",
                tableArray
        );

        return databaseObject;
    }

    @NonNull
    private JSONObject exportDatabaseTable(
            @NonNull String tableName
    ) throws JSONException {

        JSONObject tableObject =
                new JSONObject();

        tableObject.put(
                "table_name",
                tableName
        );

        JSONArray rowsArray =
                new JSONArray();

        try (Cursor cursor =
                     database.getOpenHelper()
                             .getReadableDatabase()
                             .query(
                                     "SELECT * FROM `"
                                             + tableName
                                             + "`"
                             )) {

            String[] columnNames =
                    cursor.getColumnNames();

            while (cursor.moveToNext()) {
                JSONObject rowObject =
                        new JSONObject();

                for (int columnIndex = 0;
                     columnIndex < columnNames.length;
                     columnIndex++) {

                    rowObject.put(
                            columnNames[columnIndex],
                            getCursorValue(
                                    cursor,
                                    columnIndex
                            )
                    );
                }

                rowsArray.put(
                        rowObject
                );
            }
        }

        tableObject.put(
                "row_count",
                rowsArray.length()
        );

        tableObject.put(
                "rows",
                rowsArray
        );

        return tableObject;
    }

    private Object getCursorValue(
            @NonNull Cursor cursor,
            int columnIndex
    ) {
        switch (cursor.getType(columnIndex)) {
            case Cursor.FIELD_TYPE_NULL:
                return JSONObject.NULL;

            case Cursor.FIELD_TYPE_INTEGER:
                return cursor.getLong(
                        columnIndex
                );

            case Cursor.FIELD_TYPE_FLOAT:
                return cursor.getDouble(
                        columnIndex
                );

            case Cursor.FIELD_TYPE_BLOB:
                return Base64.encodeToString(
                        cursor.getBlob(columnIndex),
                        Base64.NO_WRAP
                );

            case Cursor.FIELD_TYPE_STRING:
            default:
                return cursor.getString(
                        columnIndex
                );
        }
    }

    @NonNull
    private JSONArray exportAllSharedPreferences()
            throws JSONException {

        JSONArray preferenceFilesArray =
                new JSONArray();

        for (File preferenceFile
                : getSharedPreferenceFiles()) {

            String preferenceName =
                    removeXmlExtension(
                            preferenceFile.getName()
                    );

            if (!BackupAssetPolicy.isUserPreference(preferenceName)) continue;
            SharedPreferences sharedPreferences =
                    getSharedPreferences(preferenceName, MODE_PRIVATE);

            JSONObject preferenceFileObject =
                    new JSONObject();

            preferenceFileObject.put(
                    "preference_name",
                    preferenceName
            );

            JSONObject entriesObject =
                    new JSONObject();

            Map<String, ?> preferenceValues =
                    sharedPreferences.getAll();

            List<String> sortedKeys =
                    new ArrayList<>(
                            preferenceValues.keySet()
                    );

            Collections.sort(
                    sortedKeys
            );

            for (String key : sortedKeys) {
                if(!BackupAssetPolicy.isUserPreferenceKey(preferenceName,key))continue;
                entriesObject.put(
                        key,
                        createPreferenceValueObject(
                                preferenceValues.get(key)
                        )
                );
            }

            preferenceFileObject.put(
                    "entry_count",
                    entriesObject.length()
            );

            preferenceFileObject.put(
                    "entries",
                    entriesObject
            );

            preferenceFilesArray.put(
                    preferenceFileObject
            );
        }

        return preferenceFilesArray;
    }

    @NonNull
    private JSONObject createPreferenceValueObject(
            Object value
    ) throws JSONException {

        JSONObject valueObject =
                new JSONObject();

        if (value == null) {
            valueObject.put(
                    "type",
                    "null"
            );

            valueObject.put(
                    "value",
                    JSONObject.NULL
            );

            return valueObject;
        }

        if (value instanceof String) {
            valueObject.put(
                    "type",
                    "string"
            );

            valueObject.put(
                    "value",
                    value
            );

            return valueObject;
        }

        if (value instanceof Integer) {
            valueObject.put(
                    "type",
                    "integer"
            );

            valueObject.put(
                    "value",
                    value
            );

            return valueObject;
        }

        if (value instanceof Long) {
            valueObject.put(
                    "type",
                    "long"
            );

            valueObject.put(
                    "value",
                    value
            );

            return valueObject;
        }

        if (value instanceof Float) {
            valueObject.put(
                    "type",
                    "float"
            );

            valueObject.put(
                    "value",
                    value
            );

            return valueObject;
        }

        if (value instanceof Boolean) {
            valueObject.put(
                    "type",
                    "boolean"
            );

            valueObject.put(
                    "value",
                    value
            );

            return valueObject;
        }

        if (value instanceof Set<?>) {
            valueObject.put(
                    "type",
                    "string_set"
            );

            JSONArray setArray =
                    new JSONArray();

            List<String> sortedValues =
                    new ArrayList<>();

            for (Object setValue
                    : (Set<?>) value) {

                sortedValues.add(
                        String.valueOf(
                                setValue
                        )
                );
            }

            Collections.sort(
                    sortedValues
            );

            for (String setValue
                    : sortedValues) {

                setArray.put(
                        setValue
                );
            }

            valueObject.put(
                    "value",
                    setArray
            );

            return valueObject;
        }

        valueObject.put(
                "type",
                "string"
        );

        valueObject.put(
                "value",
                String.valueOf(value)
        );

        return valueObject;
    }

    private void writeBackupFile(
            @NonNull Uri destinationUri,
            @NonNull JSONObject backupJson
    ) throws IOException, JSONException {

        File staging = File.createTempFile("migration-export-", ".zip", getCacheDir());
        try {
            // Validate before opening the user's chosen destination.
            try (OutputStream out = new FileOutputStream(staging)) {
                BackupArchive.write(this, backupJson, out);
            }
            BackupArchive.verify(staging);
            String expected = BackupIntegrity.sha256(staging);
            try (InputStream in = new FileInputStream(staging);
                 OutputStream out = getContentResolver().openOutputStream(destinationUri, "wt")) {
                if (out == null) throw new IOException("Unable to open destination file.");
                byte[] buffer = new byte[65536];
                int count;
                while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
            }
            try (InputStream in = getContentResolver().openInputStream(destinationUri)) {
                if (in == null || !expected.equals(BackupIntegrity.sha256(in)))
                    throw new IOException("Written backup could not be verified. Keep your previous backup.");
            }
        } catch (JSONException | IOException error) {
            throw error;
        } catch (Exception error) {
            throw new IOException("Unable to verify full backup", error);
        } finally {
            staging.delete();
        }
    }

    @NonNull
    private List<File> getSharedPreferenceFiles() {
        File sharedPreferencesDirectory =
                new File(
                        getApplicationInfo().dataDir,
                        "shared_prefs"
                );

        File[] preferenceFiles =
                sharedPreferencesDirectory.listFiles(
                        (directory, fileName) ->
                                fileName != null
                                        && fileName.endsWith(
                                        ".xml"
                                )
                );

        if (preferenceFiles == null
                || preferenceFiles.length == 0) {
            return new ArrayList<>();
        }

        Arrays.sort(
                preferenceFiles,
                Comparator.comparing(
                        File::getName
                )
        );

        return new ArrayList<>(
                Arrays.asList(
                        preferenceFiles
                )
        );
    }

    @NonNull
    private String removeXmlExtension(
            @NonNull String fileName
    ) {
        if (fileName.endsWith(".xml")
                && fileName.length() > 4) {

            return fileName.substring(
                    0,
                    fileName.length() - 4
            );
        }

        return fileName;
    }

    private void showLastBackupStatus() {
        long lastBackupAt =
                getSharedPreferences(
                        BACKUP_STATE_PREFERENCES,
                        MODE_PRIVATE
                )
                        .getLong(
                                KEY_LAST_BACKUP_AT,
                                0L
                        );

        showLastBackupStatus(
                lastBackupAt
        );
    }

    private void showLastBackupStatus(
            long timestamp
    ) {
        if (timestamp <= 0L) {
            binding.textLastBackup.setText(
                    R.string.backup_last_backup_none
            );

            return;
        }

        DateTimeFormatter formatter =
                DateTimeFormatter.ofPattern(
                        "dd MMM yyyy, hh:mm a",
                        Locale.getDefault()
                );

        String formattedTime =
                Instant.ofEpochMilli(timestamp)
                        .atZone(
                                ZoneId.systemDefault()
                        )
                        .format(formatter);

        binding.textLastBackup.setText(
                getString(
                        R.string.backup_last_backup_format,
                        formattedTime
                )
        );
    }

    private void showOperationState(
            boolean inProgress,
            boolean exporting
    ) {
        operationInProgress =
                inProgress;

        binding.progressBackupExport.setVisibility(
                inProgress
                        ? View.VISIBLE
                        : View.GONE
        );

        binding.buttonCreateBackup.setEnabled(
                !inProgress
        );

        binding.buttonCreateBackup.setText(
                exporting
                        ? "Backing up"
                        : "Back up now"
        );

        binding.contentBackupExport.setAlpha(
                inProgress
                        ? 0.72f
                        : 1f
        );
    }

    private static class BackupOverview {

        private final int profileCount;
        private final int lessonProgressCount;
        private final int quizAttemptCount;
        private final int doubtCount;
        private final int[] categories;

        BackupOverview(
                int profileCount,
                int lessonProgressCount,
                int quizAttemptCount,
                int doubtCount,
                int[] categories
        ) {
            this.profileCount = profileCount;
            this.lessonProgressCount =
                    lessonProgressCount;
            this.quizAttemptCount =
                    quizAttemptCount;
            this.doubtCount = doubtCount;
            this.categories=categories;
        }
    }
}


