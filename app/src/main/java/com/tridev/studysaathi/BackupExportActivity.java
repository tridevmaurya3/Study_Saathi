package com.tridev.studysaathi;

import android.content.SharedPreferences;
import android.content.Intent;
import android.widget.*;
import android.text.format.DateFormat;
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
    private void showSchedule(String type){
        SharedPreferences p=schedule(type);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(8),dp(18),dp(8));
        String[] frequencies={"Daily","Weekly","Monthly","Custom"};
        panel.addView(fieldLabel("Frequency"));
        AutoCompleteTextView freq=new AutoCompleteTextView(this);freq.setInputType(0);
        freq.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_dropdown_item_1line,frequencies));
        freq.setText(BackupSchedule.frequency(p),false);freq.setOnClickListener(v->freq.showDropDown());panel.addView(freq);
        EditText days=new EditText(this);days.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);days.setHint("Custom interval in days");days.setText(String.valueOf(p.getInt("custom_days",2)));days.setVisibility("Custom".equals(freq.getText().toString())?View.VISIBLE:View.GONE);panel.addView(days);
        freq.setOnItemClickListener((parent,view,pos,id)->days.setVisibility("Custom".equals(freq.getText().toString())?View.VISIBLE:View.GONE));
        int[] time={BackupSchedule.hour(p),BackupSchedule.minute(p)};
        panel.addView(fieldLabel("Backup time"));
        com.google.android.material.button.MaterialButton timeButton=new com.google.android.material.button.MaterialButton(this);
        Runnable setTime=()->timeButton.setText(String.format(Locale.US,"%02d:%02d",time[0],time[1]));setTime.run();
        timeButton.setOnClickListener(v->{
            com.google.android.material.timepicker.MaterialTimePicker picker=new com.google.android.material.timepicker.MaterialTimePicker.Builder()
                .setTimeFormat(DateFormat.is24HourFormat(this)?com.google.android.material.timepicker.TimeFormat.CLOCK_24H:com.google.android.material.timepicker.TimeFormat.CLOCK_12H)
                .setHour(time[0]).setMinute(time[1]).setTitleText("Backup time").build();
            picker.addOnPositiveButtonClickListener(w->{time[0]=picker.getHour();time[1]=picker.getMinute();setTime.run();});
            picker.show(getSupportFragmentManager(),"backup_time");
        });panel.addView(timeButton);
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
        androidx.appcompat.app.AlertDialog dialog=new MaterialAlertDialogBuilder(this).setTitle(name+" Backup Settings").setView(scroll).setNegativeButton("Cancel",null).setPositiveButton("Save settings",null).create();
        dialog.setOnShowListener(d->dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            int interval=2;try{interval=Integer.parseInt(days.getText().toString());}catch(Exception ignored){}
            if("Custom".equals(freq.getText().toString())&&(interval<1||interval>365)){days.setError("Enter 1–365 days");return;}
            p.edit().putString("frequency",freq.getText().toString()).putInt("custom_days",interval).putInt("hour",time[0]).putInt("minute",time[1]).putBoolean("wifi",wifi.isChecked()).putBoolean("charging",charging.isChecked()).putBoolean("battery",battery.isChecked()).apply();
            if(type.equals("drive"))DriveAutoBackup.reschedule(this);else BackupSchedule.schedule(this,type);
            refreshDestinations();showDriveState();dialog.dismiss();
        }));dialog.show();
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


