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
import com.google.android.material.appbar.MaterialToolbar;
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
    private TextView feedback,selection,selectedCount,mappingFeedback;
    private boolean loaded;
    private android.app.Dialog mappingFixtureDialog;
    private Phase4fTransportUi phase4fTransport;
    private PrivateReleaseTransportUi privateReleaseTransport;
    @Override protected void onPause(){if(phase4fTransport!=null){phase4fTransport.close();phase4fTransport=null;}if(mappingFixtureDialog!=null){mappingFixtureDialog.dismiss();mappingFixtureDialog=null;}if(privateReleaseTransport!=null){privateReleaseTransport.close();privateReleaseTransport=null;}super.onPause();}
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if(!ProfileIdentity.isParentMode()){finish();return;}
        if(state!=null){
            profileId=state.getLong("profile",-1);profileCreatedAt=state.getLong("created",-1);
            boolean[] old=state.getBooleanArray("scopes");if(old!=null&&old.length==choices.length)System.arraycopy(old,0,choices,0,choices.length);
        }
        LinearLayout root=column();
        // StudySaathiApplication already applies safe system-bar insets to android.R.id.content.
        // Do not apply them a second time to this screen or lose its page margins.
        root.setFitsSystemWindows(false);
        root.setBackgroundResource(R.drawable.bg_app_soft_mix);
        root.setPaddingRelative(dp(12),0,dp(12),dp(8));

        // Match School Curriculum Setup's compact universal MaterialToolbar.
        // StudyPageChrome supplies the shared surface, typography, navigation and account avatar.
        MaterialToolbar header=new MaterialToolbar(this);
        header.setTag("study_page_header");
        header.setTitle("Connected Apps");
        header.setSubtitle("Family Hub integration");
        header.setTitleCentered(false);
        header.setNavigationIcon(R.drawable.ic_arrow_back);
        header.setNavigationContentDescription(R.string.study_header_back);
        header.setNavigationOnClickListener(v->getOnBackPressedDispatcher().onBackPressed());
        root.addView(header,new LinearLayout.LayoutParams(-1,dp(52)));

        // The toolbar is already fixed outside the scrollable body.
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);
        content=column();content.setPadding(0,dp(5),0,dp(8));scroll.addView(content,new ScrollView.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
        StudyPageChrome.apply(this);
        LinearLayout app=card(R.color.ss_surface);
        LinearLayout appRow=row();ImageView icon=new ImageView(this);icon.setImageResource(R.drawable.brand_family_hub);icon.setScaleType(ImageView.ScaleType.FIT_CENTER);icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        appRow.addView(icon,new LinearLayout.LayoutParams(dp(44),dp(44)));
        LinearLayout names=column();names.setPadding(dp(10),0,0,0);names.addView(label("Family Hub",17,true,R.color.ss_text_primary));names.addView(label("Pairing setup",11,true,R.color.ss_warning));appRow.addView(names,new LinearLayout.LayoutParams(0,-2,1));
        MaterialButton open=button("Open app ↗",false);open.setContentDescription("Open Family Hub");open.setTextSize(12);open.setMinHeight(dp(42));open.setPadding(dp(9),0,dp(9),0);open.setOnClickListener(v->openApp());
        if(useSingleColumn()){add(app,appRow,0);add(app,open,5);}else{appRow.addView(open,new LinearLayout.LayoutParams(-2,dp(42)));add(app,appRow,0);}
        feedback=label("",13,false,R.color.ss_text_secondary);feedback.setVisibility(View.GONE);add(app,feedback,4);
        add(content,app,0);
        LinearLayout setup=card(R.color.ss_surface);
        LinearLayout permissionHeader=row();
        TextView permissionTitle=label("Data Sharing Permissions",15,true,R.color.ss_text_primary);
        permissionHeader.addView(permissionTitle,new LinearLayout.LayoutParams(0,-2,1));
        selectedCount=label("0 selected",11,true,R.color.ss_primary);selectedCount.setPadding(dp(7),dp(4),dp(7),dp(4));selectedCount.setBackground(shape(R.color.ss_blue_soft,R.color.ss_blue_soft,9));permissionHeader.addView(selectedCount,new LinearLayout.LayoutParams(-2,-2));add(setup,permissionHeader,0);
        add(setup,label(com.tridev.studysaathi.family.DigitalStudyIntegrationSession.releaseTestBuild()?"Private Release test: create and select Integration Test Student. Only synthetic Profile and Progress are shared.":"Select a student and prepare the categories you want to share. Nothing is transferred yet.",13,false,R.color.ss_text_secondary),4);
        select=button("Loading students…",false);select.setEnabled(false);select.setOnClickListener(v->chooseStudent());add(setup,select,7);
        int[] icons={R.drawable.ic_study_person,R.drawable.ic_study_book,R.drawable.ic_study_note,R.drawable.ic_study_chart,R.drawable.ic_study_check};
        int[] fills={0xffe7efff,0xfff3eafd,0xffe4f4f5,0xffe7f4e9,0xfffff1d9};
        int[] inks={0xff2457c5,0xff7951a4,0xff187c80,0xff24794a,0xffa96d10};
        boolean single=useSingleColumn();
        for(int n=0;n<labels.length;){
            LinearLayout pair=row();pair.setGravity(Gravity.TOP);
            for(int count=0;count<2&&n<labels.length;count++,n++){
                if(single&&count==1)break;
                final int index=n;
                LinearLayout tile=row();tile.setPadding(dp(7),dp(5),dp(5),dp(5));tile.setMinimumHeight(dp(single||n==4?50:64));tile.setBackground(shape(choices[n]?R.color.ss_blue_soft:R.color.ss_surface_soft,R.color.ss_outline,11));
                ImageView glyph=new ImageView(this);glyph.setImageResource(icons[n]);glyph.setImageTintList(ColorStateList.valueOf(inks[n]));glyph.setBackground(tintedShape(fills[n],8));glyph.setPadding(dp(5),dp(5),dp(5),dp(5));glyph.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);tile.addView(glyph,new LinearLayout.LayoutParams(dp(26),dp(26)));
                MaterialCheckBox box=new MaterialCheckBox(this);boxes[n]=box;box.setText(labels[n]);box.setTextSize(12);box.setTypeface(Typeface.DEFAULT,Typeface.BOLD);box.setTextColor(getColor(R.color.ss_text_primary));box.setMinHeight(dp(44));box.setMinWidth(0);box.setPadding(dp(4),0,0,0);
                box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);box.setTextDirection(View.TEXT_DIRECTION_LOCALE);box.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);box.setSingleLine(false);box.setButtonTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{getColor(R.color.ss_primary),getColor(R.color.ss_text_secondary)}));box.setChecked(choices[n]);tile.addView(box,new LinearLayout.LayoutParams(0,-2,1));
                box.setOnCheckedChangeListener((b,checked)->{choices[index]=checked;tile.setBackground(shape(checked?R.color.ss_blue_soft:R.color.ss_surface_soft,R.color.ss_outline,11));updateSelection();});tile.setOnClickListener(v->box.toggle());
                LinearLayout.LayoutParams tileParams=new LinearLayout.LayoutParams(0,-1,1);if(count>0)tileParams.setMarginStart(dp(6));pair.addView(tile,tileParams);
                if(n==labels.length-1){n++;break;}
            }
            add(setup,pair,6);
        }
        selection=label("",13,true,R.color.ss_primary);add(setup,selection,6);
        add(setup,label("Original scanned PDFs and images are never included in this digital sharing flow.",13,false,R.color.ss_text_secondary),6);
        add(content,setup,7);
        LinearLayout mapping=card(R.color.ss_surface);
        add(mapping,label("Smart Member Mapping",15,true,R.color.ss_text_primary),0);
        add(mapping,label("Prepare an existing student for future Family Hub mapping. No profile is created or linked.",12,false,R.color.ss_text_secondary),4);
        mappingFeedback=label("Select a student above. Family verification is pending.",12,false,R.color.ss_text_secondary);
        add(mapping,mappingFeedback,5);
        add(mapping,label(com.tridev.studysaathi.registry.SecureDirectoryPreview.NOT_CONNECTED,12,false,R.color.ss_text_secondary),4);
        MaterialButton prepare=button("Check local student candidate",false);
        prepare.setOnClickListener(v->checkMappingCandidate(prepare));add(mapping,prepare,5);
        MaterialButton demo=button("Preview family mapping (demo)",false);
        demo.setOnClickListener(v->openEducationMappingPreview());add(mapping,demo,5);
        MaterialButton fixture=button("Smart mapping (persistent test)",false);
        fixture.setOnClickListener(v->openMappingFixture());add(mapping,fixture,5);
        MaterialButton cross=button("Cross-device verification (test)",false);
        cross.setOnClickListener(v->openCrossDeviceFixture());add(mapping,cross,5);
        if(BuildConfig.DEBUG){MaterialButton transport=button("Cross-device transport (USB test)",false);transport.setOnClickListener(v->openPhase4fTransport());add(mapping,transport,5);}
        if(LiveDirectoryProtocol.liveAvailable()){MaterialButton pilot=button("Secure live directory verification",false);pilot.setOnClickListener(v->{try{LiveDirectoryPilotUi.open(this,com.google.firebase.auth.FirebaseAuth.getInstance(),com.google.firebase.auth.FirebaseAuth.getInstance(com.tridev.studysaathi.family.DigitalStudyIntegrationSession.open(this)));}catch(RuntimeException e){mappingFeedback.setText("Live directory unavailable.");}});add(mapping,pilot,5);}
        if(LiveDirectoryRehearsal.available()){MaterialButton preview=button("Live directory (isolated rehearsal)",false);preview.setOnClickListener(v->LiveDirectoryRehearsal.open(this));add(mapping,preview,5);}
        if(PrivateReleaseClient.enabled()&&com.tridev.studysaathi.family.DigitalStudyIntegrationSession.releaseTestBuild()){MaterialButton transport=button("Secure cross-device verification (private release)",false);transport.setOnClickListener(v->openPrivateReleaseTransport());add(mapping,transport,5);}
        MaterialButton permanent=button("Permanent mapping & automatic sync",false);
        permanent.setOnClickListener(v->SmartMappingStudyUi.open(this));add(mapping,permanent,5);
        add(content,mapping,7);
        LinearLayout stateCard=card(R.color.ss_yellow_soft);stateCard.setBackground(shape(R.color.ss_yellow_soft,R.color.ss_yellow_border,18));
        if(com.tridev.studysaathi.family.DigitalStudyIntegrationSession.configured()){
            try{
                new com.tridev.studysaathi.family.DigitalStudyPairingPanel(this,stateCard,
                        com.tridev.studysaathi.family.DigitalStudyIntegrationSession.open(this),
                        new com.tridev.studysaathi.family.DigitalStudyPairingPanel.Consent(){
                            public long profileId(){return loaded&&selectedProfileExists()?profileId:-1;}
                            public long createdAt(){return profileCreatedAt;}
                            public String studentLabel(){
                                for(StudentProfileEntity p:profiles)if(p.getProfileId()==profileId&&p.getCreatedAt()==profileCreatedAt)
                                    return p.getStudentName()+" · "+p.getStudentClass();
                                return "Selected student";
                            }
                            public java.util.List<String> scopes(){
                                String[] keys={"profile","curriculum","digital_content","progress","quiz_results"};
                                java.util.List<String> result=new java.util.ArrayList<>();
                                for(int i=0;i<choices.length;i++)if(choices[i])result.add(keys[i]);return result;
                            }
                        });
            }catch(RuntimeException error){stateCard.removeAllViews();add(stateCard,label("Integration setup invalid. Pairing remains disabled.",15,true,R.color.ss_warning),0);}
        }else{
            add(stateCard,label("Pairing unavailable",15,true,R.color.ss_warning),0);
            add(stateCard,label(com.tridev.studysaathi.family.DigitalStudyIntegrationSession.setupIssue(),13,false,R.color.ss_text_primary),4);

            if(com.tridev.studysaathi.family.DigitalStudyIntegrationSession.canLinkGoogle()||com.tridev.studysaathi.family.DigitalStudyIntegrationSession.canRefreshGoogle()){
                TextView linkInfo=label("Link your current app account to the same Google email. Your existing Firebase user ID and data remain in place.",12,false,R.color.ss_text_primary);
                add(stateCard,linkInfo,7);
                MaterialButton link=button("Link Google Account",true);
                MaterialButton refresh=button("Refresh account status",false);
                link.setVisibility(com.tridev.studysaathi.family.DigitalStudyIntegrationSession.canLinkGoogle()?View.VISIBLE:View.GONE);
                add(stateCard,link,7);add(stateCard,refresh,5);
                java.util.function.BiConsumer<Boolean,String> result=(ok,message)->{
                    if(!(!isFinishing()&&!isDestroyed()&&ProfileIdentity.isParentMode()))return;
                    link.setEnabled(true);refresh.setEnabled(true);
                    link.setVisibility(com.tridev.studysaathi.family.DigitalStudyIntegrationSession.canLinkGoogle()?View.VISIBLE:View.GONE);
                    linkInfo.setText(message);
                    if(ok)recreate();
                };
                link.setOnClickListener(v->new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setTitle("Link Google Account")
                    .setMessage("Choose the Google account with the same email as your current app login. This adds a sign-in method to your existing account. It does not create a new account or share study data.")
                    .setNegativeButton("Cancel",null)
                    .setPositiveButton("Link",(dialog,which)->{
                        link.setEnabled(false);refresh.setEnabled(false);
                        com.tridev.studysaathi.family.DigitalStudyIntegrationSession.linkHostGoogle(this,()->!isFinishing()&&!isDestroyed()&&ProfileIdentity.isParentMode(),result);
                    }).show());
                refresh.setOnClickListener(v->{
                    link.setEnabled(false);refresh.setEnabled(false);
                    com.tridev.studysaathi.family.DigitalStudyIntegrationSession.refreshHostGoogle(this,result);
                });
            }
        }
        add(content,stateCard,7);updateSelection();loadProfiles();
    }
    private boolean fixtureCurrent(String uid){
        com.google.firebase.auth.FirebaseUser u=com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
        return !isFinishing()&&!isDestroyed()&&ProfileIdentity.isParentMode()&&u!=null&&uid.equals(u.getUid())&&
            getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED);
    }
    private void openMappingFixture(){
        com.google.firebase.auth.FirebaseUser user=com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
        if(user==null||!fixtureCurrent(user.getUid())){mappingFeedback.setText("Existing parent account required.");return;}
        String uid=user.getUid();
        try{
            com.tridev.studysaathi.registry.StudentMappingFixtureStore store=new com.tridev.studysaathi.registry.StudentMappingFixtureStore(this,uid);
            com.tridev.studysaathi.registry.StudentMappingFixture fixture=store.load();
            mappingFixtureDialog=new android.app.Dialog(this);mappingFixtureDialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
            showMappingFixtureList(uid,store,fixture);
            mappingFixtureDialog.show();
            android.view.Window window=mappingFixtureDialog.getWindow();
            if(window!=null){window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(getColor(R.color.ss_surface)));window.setLayout(-1,-1);}
        }catch(java.io.IOException|RuntimeException e){mappingFeedback.setText("Fixture unavailable. No real mapping written.");}
    }
    private LinearLayout fixturePage(String title,String subtitle,Runnable back){
        LinearLayout root=column();root.setBackgroundResource(R.drawable.bg_app_soft_mix);root.setPadding(dp(12),dp(12),dp(12),dp(12));
        LinearLayout header=card(R.color.ss_surface);LinearLayout line=row();MaterialButton arrow=button("‹",false);
        arrow.setContentDescription("Back");arrow.setOnClickListener(v->back.run());line.addView(arrow,new LinearLayout.LayoutParams(dp(52),dp(48)));
        LinearLayout titles=column();titles.setPadding(dp(10),0,0,0);add(titles,label(title,18,true,R.color.ss_text_primary),0);add(titles,label(subtitle,12,false,R.color.ss_text_secondary),4);
        line.addView(titles,new LinearLayout.LayoutParams(0,-2,1));add(header,line,0);add(root,header,0);
        ScrollView scroll=new ScrollView(this);LinearLayout body=column();scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        add(body,label("Local synthetic fixture · No directory or study access",13,true,R.color.ss_warning),8);
        mappingFixtureDialog.setContentView(root);return body;
    }
    private void openPrivateReleaseTransport(){
        if(!PrivateReleaseClient.enabled()||!com.tridev.studysaathi.family.DigitalStudyIntegrationSession.releaseTestBuild())return;
        com.google.firebase.auth.FirebaseAuth host=com.google.firebase.auth.FirebaseAuth.getInstance();
        com.google.firebase.auth.FirebaseUser h=host.getCurrentUser();
        if(h==null||!fixtureCurrent(h.getUid())){mappingFeedback.setText("Existing parent session required.");return;}
        try{
            com.google.firebase.auth.FirebaseAuth shared=com.google.firebase.auth.FirebaseAuth.getInstance(com.tridev.studysaathi.family.DigitalStudyIntegrationSession.open(this));
            com.google.firebase.auth.FirebaseUser u=shared.getCurrentUser();
            if(u==null||!com.tridev.studysaathi.family.DigitalStudyIntegrationSession.verified(shared)){mappingFeedback.setText("Verified integration account required.");return;}
            String uid=h.getUid(),sid=u.getUid();
            if(privateReleaseTransport!=null)privateReleaseTransport.close();
            privateReleaseTransport=new PrivateReleaseTransportUi(this,()->fixtureCurrent(uid)&&shared.getCurrentUser()!=null&&sid.equals(shared.getCurrentUser().getUid())&&com.tridev.studysaathi.family.DigitalStudyIntegrationSession.verified(shared),host,shared);
            privateReleaseTransport.show();
        }catch(RuntimeException e){mappingFeedback.setText("Private release transport unavailable. No access granted.");}
    }
    private void openPhase4fTransport(){
        if(!BuildConfig.DEBUG)return;
        com.google.firebase.auth.FirebaseUser host=com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
        if(host==null||!fixtureCurrent(host.getUid())){mappingFeedback.setText("Existing parent account required for USB test.");return;}
        String uid=host.getUid();
        if(phase4fTransport!=null)phase4fTransport.close();
        phase4fTransport=new Phase4fTransportUi(this,()->fixtureCurrent(uid));
        phase4fTransport.show();
    }
    // UI rehearsal only: no real directory, QR transport, account tokens or Room writes.
    private void openCrossDeviceFixture(){
        com.google.firebase.auth.FirebaseUser host=com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
        if(host==null||!fixtureCurrent(host.getUid())){mappingFeedback.setText("Existing parent account required.");return;}
        try{
            com.google.firebase.auth.FirebaseAuth shared=com.google.firebase.auth.FirebaseAuth.getInstance(com.tridev.studysaathi.family.DigitalStudyIntegrationSession.open(this));
            if(!com.tridev.studysaathi.family.DigitalStudyIntegrationSession.verified(shared)||shared.getCurrentUser()==null){mappingFeedback.setText("Verified integration account required for the local rehearsal.");return;}
            String uid=host.getUid(),sharedUid=shared.getCurrentUser().getUid();
            java.util.function.BooleanSupplier current=()->fixtureCurrent(uid)&&shared.getCurrentUser()!=null&&sharedUid.equals(shared.getCurrentUser().getUid())&&com.tridev.studysaathi.family.DigitalStudyIntegrationSession.verified(shared);
            mappingFixtureDialog=new android.app.Dialog(this);mappingFixtureDialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
            showCrossDeviceRequest(current);
            mappingFixtureDialog.show();
            android.view.Window window=mappingFixtureDialog.getWindow();
            if(window!=null){window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(getColor(R.color.ss_surface)));window.setLayout(-1,-1);}
        }catch(RuntimeException e){mappingFeedback.setText("Local rehearsal unavailable. No access granted.");}
    }
    private boolean crossCurrent(java.util.function.BooleanSupplier current){
        if(mappingFixtureDialog==null)return false;
        if(!current.getAsBoolean()){mappingFixtureDialog.dismiss();mappingFixtureDialog=null;return false;}
        return true;
    }
    private void showCrossDeviceRequest(java.util.function.BooleanSupplier current){
        if(!crossCurrent(current))return;
        LinearLayout body=fixturePage("Family Verification","Study Saathi · Cross-device test",()->mappingFixtureDialog.dismiss());
        add(body,label("Local UI rehearsal only. No device communication.",13,true,R.color.ss_warning),8);
        LinearLayout request=card(R.color.ss_surface);
        add(request,label("Private verification request (sample)",16,true,R.color.ss_text_primary),0);
        add(request,label("Google integration account verified locally",13,false,R.color.ss_text_secondary),6);
        MaterialButton create=button("Create sample request",true);add(request,create,9);add(body,request,8);
        create.setOnClickListener(v->{if(crossCurrent(current))showCrossDeviceWaiting(current,android.os.SystemClock.elapsedRealtime()+120000);});
    }
    private void showCrossDeviceWaiting(java.util.function.BooleanSupplier current,long deadline){
        if(!crossCurrent(current))return;
        LinearLayout body=fixturePage("Family Verification","Sample request · No network",()->showCrossDeviceRequest(current));
        LinearLayout request=card(R.color.ss_surface);
        add(request,label("Sample verification code",16,true,R.color.ss_text_primary),0);
        add(request,label("DEMO-CROSS-DEVICE",18,true,R.color.ss_primary),10);
        add(request,label("Expires after 2 minutes. Enter this sample in the Family Hub rehearsal. QR scanning and live delivery are disabled.",13,false,R.color.ss_text_secondary),8);
        add(body,request,8);
        TextView status=label("Waiting for simulated approval",14,true,R.color.ss_warning);add(body,status,8);
        MaterialButton approve=button("Simulate approved response",true);add(body,approve,10);
        approve.setOnClickListener(v->{if(!crossCurrent(current))return;if(android.os.SystemClock.elapsedRealtime()>=deadline){status.setText("Request expired. Create a new sample.");approve.setEnabled(false);return;}showCrossDeviceResult(current);});
        MaterialButton cancel=button("Cancel request",false);cancel.setOnClickListener(v->{if(crossCurrent(current))showCrossDeviceRequest(current);});add(body,cancel,6);
        android.app.Dialog page=mappingFixtureDialog;
        status.postDelayed(()->{if(page==mappingFixtureDialog&&status.isAttachedToWindow()){status.setText("Request expired. Create a new sample.");approve.setEnabled(false);}},120000);
    }
    private void showCrossDeviceResult(java.util.function.BooleanSupplier current){
        if(!crossCurrent(current))return;
        LinearLayout body=fixturePage("Smart Member Mapping","Simulated directory · Read only",()->showCrossDeviceRequest(current));
        add(body,label("Sample response accepted · no access granted",14,true,R.color.ss_primary),8);
        try {
            java.util.Map<String,Object> wire=new java.util.LinkedHashMap<>();
            wire.put("version",1);wire.put("familyId","demo-family");wire.put("memberRole","GUARDIAN");
            wire.put("sharingGranted",false);wire.put("profileMappingGranted",false);
            java.util.List<java.util.Map<String,Object>> rows=new java.util.ArrayList<>();
            String[][] values={{"demo-guardian","Demo Mother","GUARDIAN"},{"demo-child-a","Demo Child A","CHILD"},{"demo-child-c","Demo Child C","CHILD"}};
            for(String[] x:values){java.util.Map<String,Object> entry=new java.util.LinkedHashMap<>();entry.put("profileId",x[0]);entry.put("name",x[1]);entry.put("relationship",x[2]);rows.add(entry);}
            wire.put("rows",rows);
            com.tridev.studysaathi.registry.SecureDirectoryPreview preview=com.tridev.studysaathi.registry.SecureDirectoryPreview.parse(wire);
            for(com.tridev.studysaathi.registry.SecureDirectoryPreview.Relationship relation:com.tridev.studysaathi.registry.SecureDirectoryPreview.Relationship.values()){
                add(body,label(relation==com.tridev.studysaathi.registry.SecureDirectoryPreview.Relationship.GUARDIAN?"Guardian group (fixture)":"Student group (fixture)",16,true,R.color.ss_text_primary),12);
                for(com.tridev.studysaathi.registry.SecureDirectoryPreview.Row person:preview.rows){
                    if(person.relationship!=relation)continue;LinearLayout c=card(R.color.ss_surface);add(c,label(person.name,16,true,R.color.ss_text_primary),0);
                    add(c,label(relation==com.tridev.studysaathi.registry.SecureDirectoryPreview.Relationship.GUARDIAN?"Approved guardian · sample":"Not mapped · review only",13,false,R.color.ss_text_secondary),5);
                    if(relation==com.tridev.studysaathi.registry.SecureDirectoryPreview.Relationship.CHILD){
                        MaterialButton review=button("Review mapping preview",false);review.setOnClickListener(v->{if(!crossCurrent(current))return;LinearLayout page=fixturePage(person.name,"Preview only",()->showCrossDeviceResult(current));LinearLayout info=card(R.color.ss_surface);add(info,label("Existing student or new student may be reviewed in a later phase. No real records changed.",14,false,R.color.ss_text_secondary),0);add(page,info,8);});add(c,review,7);
                    }
                    add(body,c,7);
                }
            }
        }catch(RuntimeException e){add(body,label("Invalid sample response. No access granted.",13,true,R.color.ss_warning),8);}
        add(body,label("No study records, real directory or permanent mapping saved.",13,false,R.color.ss_text_secondary),10);
        MaterialButton refresh=button("Refresh verification",false);refresh.setOnClickListener(v->showCrossDeviceRequest(current));add(body,refresh,8);
    }
    private void showMappingFixtureList(String uid,com.tridev.studysaathi.registry.StudentMappingFixtureStore store,com.tridev.studysaathi.registry.StudentMappingFixture f){
        if(!fixtureCurrent(uid)||mappingFixtureDialog==null)return;
        LinearLayout body=fixturePage("Smart Member Mapping","Family Hub integration",()->mappingFixtureDialog.dismiss());
        add(body,label("Student group (fixture)",15,true,R.color.ss_text_primary),12);
        for(String child:com.tridev.studysaathi.registry.StudentMappingFixture.CHILDREN){
            LinearLayout card=card(R.color.ss_surface);add(card,label("Demo Child "+child.substring(child.length()-1),16,true,R.color.ss_text_primary),0);
            Long existing=f.mapped(child);add(card,label(existing==null?"Not mapped":com.tridev.studysaathi.registry.StudentMappingFixture.label(existing)+" · Test binding",13,false,R.color.ss_text_secondary),4);
            MaterialButton edit=button(existing==null?"Review mapping":"Manage test mapping",false);
            edit.setOnClickListener(v->{if(fixtureCurrent(uid))showMappingFixtureEdit(uid,store,f,child);});add(card,edit,7);add(body,card,7);
        }
    }
    private void showMappingFixtureEdit(String uid,com.tridev.studysaathi.registry.StudentMappingFixtureStore store,com.tridev.studysaathi.registry.StudentMappingFixture f,String child){
        if(!fixtureCurrent(uid))return;
        LinearLayout body=fixturePage("Smart Member Mapping","Demo Child "+child.substring(child.length()-1),()->showMappingFixtureList(uid,store,f));
        LinearLayout options=card(R.color.ss_surface);add(options,label("Mapping options",15,true,R.color.ss_text_primary),0);
        String[] modes={"Link existing student","Create new student (fixture)","Skip"};
        final int[] mode={0};final long[] selected={1};
        MaterialButton selectMode=button(modes[0]+" ▾",false);MaterialButton selectStudent=button(com.tridev.studysaathi.registry.StudentMappingFixture.label(1)+" ▾",false);
        selectMode.setOnClickListener(v->StudyChoiceDialog.show(this,"Mapping option",modes,mode[0],(d,i)->{if(!fixtureCurrent(uid))return;mode[0]=i;selectMode.setText(modes[i]+" ▾");selectStudent.setVisibility(i==0?View.VISIBLE:View.GONE);}));
        selectStudent.setOnClickListener(v->StudyChoiceDialog.show(this,"Existing fixture student",new String[]{com.tridev.studysaathi.registry.StudentMappingFixture.label(1),com.tridev.studysaathi.registry.StudentMappingFixture.label(2)},(int)selected[0]-1,(d,i)->{if(!fixtureCurrent(uid))return;selected[0]=i+1;selectStudent.setText(com.tridev.studysaathi.registry.StudentMappingFixture.label(selected[0])+" ▾");}));
        add(options,selectMode,7);add(options,selectStudent,7);add(body,options,8);
        add(body,label("Existing student records, grade, books and progress stay unchanged.",13,false,R.color.ss_text_secondary),8);
        TextView message=label("",13,true,R.color.ss_warning);add(body,message,6);
        MaterialButton review=button("Review mapping",true);
        review.setOnClickListener(v->{
            if(!fixtureCurrent(uid))return;if(mode[0]==2){showMappingFixtureList(uid,store,f);return;}
            long student=mode[0]==1?f.newId(child):selected[0];
            com.tridev.studysaathi.registry.StudentMappingPlanner.Result result=f.review(child,student,true);
            if(result!=com.tridev.studysaathi.registry.StudentMappingPlanner.Result.READY&&result!=com.tridev.studysaathi.registry.StudentMappingPlanner.Result.ALREADY_MAPPED){message.setText("Mapping conflict. Unlink existing test binding first.");return;}
            LinearLayout confirmation=fixturePage("Review mapping","Fixture only",()->showMappingFixtureEdit(uid,store,f,child));
            LinearLayout details=card(R.color.ss_surface);add(details,label("Demo Child "+child.substring(child.length()-1),16,true,R.color.ss_text_primary),0);
            add(details,label(com.tridev.studysaathi.registry.StudentMappingFixture.label(student),14,false,R.color.ss_text_primary),6);
            add(details,label("No actual student created or modified. No access granted.",13,false,R.color.ss_text_secondary),6);add(confirmation,details,8);
            MaterialButton save=button("Save test mapping",true);save.setOnClickListener(w->{if(!fixtureCurrent(uid))return;try{f.save(child,student,true);store.save(f);showMappingFixtureList(uid,store,f);}catch(java.io.IOException|RuntimeException e){mappingFixtureDialog.dismiss();mappingFeedback.setText("Fixture save failed. Reopen to verify.");}});add(confirmation,save,12);
        });add(body,review,10);
        if(f.mapped(child)!=null){
            MaterialButton revoke=button("Unlink test mapping",false);
            revoke.setOnClickListener(v->{
                if(!fixtureCurrent(uid))return;
                LinearLayout confirm=fixturePage("Unlink test mapping?","Fixture only",()->showMappingFixtureEdit(uid,store,f,child));
                add(confirm,label("Only the synthetic binding will be removed. Real student records remain unchanged.",14,false,R.color.ss_text_primary),10);
                LinearLayout actions=row();MaterialButton cancel=button("Cancel",false),unlink=button("Unlink",true);
                actions.addView(cancel,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams space=new LinearLayout.LayoutParams(0,-2,1);space.setMarginStart(dp(8));actions.addView(unlink,space);add(confirm,actions,12);
                cancel.setOnClickListener(w->showMappingFixtureEdit(uid,store,f,child));
                unlink.setOnClickListener(w->{if(!fixtureCurrent(uid))return;try{f.unlink(child);store.save(f);showMappingFixtureList(uid,store,f);}catch(java.io.IOException|RuntimeException e){mappingFixtureDialog.dismiss();mappingFeedback.setText("Fixture save failed. Reopen to verify.");}});
            });
            add(body,revoke,7);
        }
    }
    private void openEducationMappingPreview(){
        if(!ProfileIdentity.isParentMode()||isFinishing()||isDestroyed())return;
        StringBuilder guardians=new StringBuilder("Guardian group (fictional)\n");
        StringBuilder students=new StringBuilder("\nStudent group (fictional)\n");
        for(com.tridev.studysaathi.registry.EducationMappingPreview.Row row:
                com.tridev.studysaathi.registry.EducationMappingPreview.rows()){
            if(row.role==com.tridev.studysaathi.registry.EducationMappingPreview.Role.GUARDIAN)
                guardians.append(row.label).append('\n');
            else students.append(row.label).append('\n');
        }
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle("Smart Member Mapping · Demo")
            .setMessage(guardians.toString()+students+"\nNo real directory has been received. Nothing is linked.")
            .setNegativeButton("Close",null)
            .setPositiveButton("Review mapping",(d,w)->reviewDemoStudentMapping()).show();
    }
    private void reviewDemoStudentMapping(){
        if(!ProfileIdentity.isParentMode()||isFinishing()||isDestroyed())return;
        int[] chosen={0};
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle("Review Demo Child A")
            .setSingleChoiceItems(new String[]{"Use existing student","Create new student","Skip"},0,(d,i)->chosen[0]=i)
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Review only",(d,w)->{
                if(!ProfileIdentity.isParentMode()||isFinishing()||isDestroyed())return;
                String answer=com.tridev.studysaathi.registry.EducationMappingPreview.review(
                    com.tridev.studysaathi.registry.EducationMappingPreview.Choice.values()[chosen[0]]);
                new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setTitle("Mapping preview")
                    .setMessage(answer+"\n\nNo student created, modified or linked. No access granted.")
                    .setPositiveButton("Done",null).show();
            }).show();
    }
    private void checkMappingCandidate(MaterialButton button){
        if(!ProfileIdentity.isParentMode()||!loaded||!selectedProfileExists()){
            mappingFeedback.setText("Select an existing available student first.");return;
        }
        com.google.firebase.auth.FirebaseUser user=com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
        if(user==null){mappingFeedback.setText("Sign in to your existing Study Saathi account first.");return;}
        final String uid=user.getUid();
        final long chosenId=profileId,chosenCreated=profileCreatedAt;
        button.setEnabled(false);mappingFeedback.setText("Checking the existing local student…");
        new StudentProfileRepository(this).getAllProfiles(new StudentProfileRepository.ProfilesCallback(){
            @Override public void onSuccess(@NonNull List<StudentProfileEntity> rows){
                if(isFinishing()||isDestroyed())return;
                button.setEnabled(true);
                com.google.firebase.auth.FirebaseUser current=com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
                if(!ProfileIdentity.isParentMode()||current==null||!uid.equals(current.getUid())||
                    chosenId!=profileId||chosenCreated!=profileCreatedAt){
                    mappingFeedback.setText("Account or student changed. Check again.");return;
                }
                java.util.List<com.tridev.studysaathi.registry.StudentMappingPlanner.LocalStudent> candidates=new java.util.ArrayList<>();
                if(rows==null){mappingFeedback.setText("Local student unavailable. Nothing linked.");return;}
                for(StudentProfileEntity row:rows)if(row!=null&&row.getProfileId()>0&&row.getCreatedAt()>0)
                    candidates.add(new com.tridev.studysaathi.registry.StudentMappingPlanner.LocalStudent(row.getProfileId(),row.getCreatedAt()));
                com.tridev.studysaathi.registry.LocalMappingReadiness.Result result=
                    com.tridev.studysaathi.registry.LocalMappingReadiness.inspect(chosenId,chosenCreated,candidates);
                mappingFeedback.setText(result==com.tridev.studysaathi.registry.LocalMappingReadiness.Result.AWAITING_FAMILY_VERIFICATION
                    ?"Local candidate confirmed. Awaiting authorized Family Hub child identity. No mapping saved."
                    :"Student identity is stale or ambiguous. No mapping saved.");
            }
            @Override public void onError(@NonNull Exception error){
                if(isFinishing()||isDestroyed())return;
                button.setEnabled(true);mappingFeedback.setText("Local check failed. No mapping saved.");
            }
        });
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
                profiles.clear();for(StudentProfileEntity p:rows)if(p.getProfileId()>0&&p.getCreatedAt()>0&&(!com.tridev.studysaathi.family.DigitalStudyIntegrationSession.releaseTestBuild()||"Integration Test Student".equals(p.getStudentName())))profiles.add(p);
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
                if(mappingFeedback!=null)mappingFeedback.setText("New local selection. Check the candidate again.");
                for(int n=0;n<choices.length;n++){choices[n]=false;boxes[n].setChecked(false);}
            }
            updateSelection();
        });
    }
    private void updateSelection(){
        if(selection==null)return;
        int count=0;for(boolean checked:choices)if(checked)count++;
        if(selectedCount!=null)selectedCount.setText(count+" selected");
        StudentProfileEntity chosen=null;for(StudentProfileEntity p:profiles)if(p.getProfileId()==profileId&&p.getCreatedAt()==profileCreatedAt){chosen=p;break;}
        if(loaded){select.setText(chosen==null?(profiles.isEmpty()?"No students available":"Select student ▾"):chosen.getStudentName()+" ▾");select.setEnabled(!profiles.isEmpty());select.setOnClickListener(v->chooseStudent());}
        selection.setText((chosen==null?"Select a student":chosen.getStudentName())+" • "+count+" categories selected (local only)");
    }
    private boolean useSingleColumn(){return getResources().getConfiguration().screenWidthDp<340||getResources().getConfiguration().fontScale>1.2f;}
    private GradientDrawable tintedShape(int fill,int radius){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));return d;}
    private void openApp(){
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage("com.tridev.familyhub");
            if (launch == null) throw new ActivityNotFoundException();
            startActivity(launch);
            feedback.setVisibility(View.GONE);
        } catch (ActivityNotFoundException missing) {
            feedback.setText("Install or enable Family Hub in this Android profile to open it here. Pairing can use another device.");
            feedback.setVisibility(View.VISIBLE);
        } catch (SecurityException blocked) {
            feedback.setText("Android blocked opening Family Hub. Check your device or work profile restrictions.");
            feedback.setVisibility(View.VISIBLE);
        }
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





