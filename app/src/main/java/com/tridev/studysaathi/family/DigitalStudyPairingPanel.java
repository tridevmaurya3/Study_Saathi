package com.tridev.studysaathi.family;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.EditText;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.gms.tasks.Task;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.*;
import com.tridev.studysaathi.R;
import com.tridev.studysaathi.ui.ProfileIdentity;
import com.tridev.studysaathi.ui.widget.StudyChoiceDialog;
import java.util.ArrayList;
import java.util.List;

/** Debug-configured pairing controls; no educational record transfer. */
public final class DigitalStudyPairingPanel {
    private final AppCompatActivity activity;
    private final FirebaseApp app;
    private final FirebaseAuth auth;
    private final FirebaseFirestore db;
    private final LinearLayout body;
    private final EditText email,password,code;
    private final TextView status,account;
    private final java.util.List<MaterialButton> buttons=new java.util.ArrayList<>();
    private boolean busy;
    private final Object extendedConfirmLock=new Object();
    private long extendedAttempt;
    public interface Consent { long profileId(); long createdAt(); List<String> scopes(); String studentLabel(); }
    private final Consent consent;
    private final DigitalStudyPairingRepository repository;

    public DigitalStudyPairingPanel(AppCompatActivity activity,LinearLayout body,FirebaseApp app, Consent consent){
        this.activity=activity;this.body=body;this.app=app;auth=FirebaseAuth.getInstance(app);db=FirebaseFirestore.getInstance(app);
        this.consent=consent;repository=new DigitalStudyPairingRepository(app);
        add(text(DigitalStudyIntegrationSession.releaseTestBuild()?"Private Release integration test · synthetic data only":"Integration account (isolated test service)",15));
        account=text("",13);add(account);
        email=input("Integration email",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        password=input("Integration password",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        password.setSaveEnabled(false);email.setSaveEnabled(false);add(email);add(password);
        if(DigitalStudyIntegrationSession.releaseTestBuild()){email.setVisibility(View.GONE);password.setVisibility(View.GONE);}
        code=input("32-character private pairing code",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        code.setSaveEnabled(false);
        status=text("No pairing checked. No study data is transferred.",13);
        action("Sign in to integration",()->{
            if(auth.getCurrentUser()!=null){message("Sign out of the integration account first.");return;}
            if(DigitalStudyIntegrationSession.releaseTestBuild()){message("Release test requires Continue with Google.");return;}
            String address=email.getText().toString().trim(),secret=password.getText().toString();password.setText("");
            if(address.isEmpty()||secret.isEmpty()){message("Enter the separate integration account credentials.");return;}
            run(auth.signInWithEmailAndPassword(address,secret),ignored->{renderAccount();message(verified()?"Verified integration account ready.":"Email verification required. Verify the account, then refresh.");});
        });
        action("Continue with Google",this::signInGoogle);
        action("Refresh account verification",()->{
            FirebaseUser user=auth.getCurrentUser();if(user==null){message("Sign in first.");return;}
            run(user.reload(),ignored->{renderAccount();message(verified()?"Account verified.":"Email is not verified yet.");});
        });
        action("Sign out of integration",()->{synchronized(extendedConfirmLock){extendedAttempt++;DigitalStudySyncWorker.stopAll(activity);auth.signOut();}code.setText("");password.setText("");renderAccount();message("Integration account signed out. Existing app account is unchanged.");});
        add(code);
        action("Connect my Google account",this::createSameAccountConnection);
        action("Create private invite",this::createInvite);
        action("Review connection requests",this::showRequests);
        action("Check pairing status",this::checkStatus);
        action("Start test sync now & background",this::startSync);
        if(!DigitalStudyIntegrationSession.releaseTestBuild())action("Extended digital study test",this::startExtended);
        action("Sync status",this::syncStatus);
        action("Pause test sync",this::pauseSync);
        action("Disconnect pairing",this::disconnect);
        add(status);renderAccount();
    }

    // Obtain a credential for the existing application's OAuth audience (safelisted
    // in the shared project). Authenticate ONLY the named integration Firebase app.
    // The two host apps can use different Google accounts, but each must confirm
    // its own currently signed-in account before it can access integration data.
    private void signInGoogle(){
        if(!alive()||busy)return;
        if(auth.getCurrentUser()!=null){message("Sign out of the integration account first. Your app login will stay unchanged.");return;}
        FirebaseUser host=FirebaseAuth.getInstance().getCurrentUser();
        String hostGoogle=googleProviderUid(host);
        if(host==null||hostGoogle.isEmpty()||host.getEmail()==null||!host.isEmailVerified()){
            message("Sign in to this app with your verified Google account first.");return;
        }
        final String hostUid=host.getUid(),hostEmail=host.getEmail();
        int clientId=activity.getResources().getIdentifier("default_web_client_id","string",activity.getPackageName());
        if(clientId==0){message("Google sign-in configuration missing. Keep your existing app Firebase configuration.");return;}
        String audience=activity.getString(clientId);
        if(!audience.endsWith(".apps.googleusercontent.com")){message("Invalid Google sign-in configuration.");return;}
        busy=true;setEnabled(false);message("Choose your current app Google account.");
        try{
            androidx.credentials.GetCredentialRequest request=new androidx.credentials.GetCredentialRequest.Builder()
                .addCredentialOption(new com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption.Builder(audience).build()).build();
            androidx.credentials.CredentialManager.create(activity).getCredentialAsync(activity,request,
                new android.os.CancellationSignal(),androidx.core.content.ContextCompat.getMainExecutor(activity),
                new androidx.credentials.CredentialManagerCallback<androidx.credentials.GetCredentialResponse,androidx.credentials.exceptions.GetCredentialException>(){
                    @Override public void onResult(androidx.credentials.GetCredentialResponse response){
                        if(!alive()||!hostStillMatches(hostUid,hostGoogle)||auth.getCurrentUser()!=null){
                            finishGoogle("Account changed. Try again.");return;
                        }
                        try{
                            androidx.credentials.Credential credential=response.getCredential();
                            if(!(credential instanceof androidx.credentials.CustomCredential)){
                                finishGoogle("Google account credential unavailable.");return;
                            }
                            com.google.android.libraries.identity.googleid.GoogleIdTokenCredential google=
                                com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.createFrom(credential.getData());
                            if(!hostEmail.equalsIgnoreCase(google.getId())){
                                finishGoogle("Choose the Google account currently signed in to this app.");return;
                            }
                            auth.signInWithCredential(com.google.firebase.auth.GoogleAuthProvider.getCredential(google.getIdToken(),null))
                                .addOnCompleteListener(done->{
                                    FirebaseUser signed=auth.getCurrentUser();
                                    if(!done.isSuccessful()){
                                        finishGoogle("Google integration sign-in failed. Check the shared Firebase OAuth allowlist and connection.");return;
                                    }
                                    if(!alive()||!hostStillMatches(hostUid,hostGoogle)||!verified()||
                                            !hostGoogle.equals(googleProviderUid(signed))){
                                        auth.signOut();finishGoogle("Account verification failed or the app account changed. No integration data shared.");return;
                                    }
                                    finishGoogle("Google integration account verified. No data is shared until a connection is approved.");
                                });
                        }catch(Exception error){finishGoogle("Unable to verify Google account. Please try again.");}
                    }
                    @Override public void onError(androidx.credentials.exceptions.GetCredentialException error){
                        finishGoogle("Google account selection cancelled or unavailable. Try again.");
                    }
                });
        }catch(RuntimeException error){finishGoogle("Google account selection unavailable.");}
    }
    private static String googleProviderUid(FirebaseUser user){
        if(user!=null)for(com.google.firebase.auth.UserInfo info:user.getProviderData())
            if("google.com".equals(info.getProviderId())&&info.getUid()!=null)return info.getUid();
        return "";
    }
    private static boolean hostStillMatches(String uid,String googleUid){
        FirebaseUser current=FirebaseAuth.getInstance().getCurrentUser();
        return current!=null&&current.isEmailVerified()&&uid.equals(current.getUid())&&googleUid.equals(googleProviderUid(current));
    }
    private void finishGoogle(String result){
        busy=false;
        if(alive()){setEnabled(true);renderAccount();message(result);}
    }

    // Same-account sharing is a distinct, owner-only pilot. It never creates a
    // recipient request or grants another UID access. Require the Google subject
    // to match the host login as well as the shared project's verified UID.
    static boolean sameAccountGrant(DocumentSnapshot grant,FirebaseUser integration,FirebaseUser host){
        if(grant==null||integration==null||host==null||!integration.isEmailVerified()||!host.isEmailVerified()
                ||!"same_account".equals(grant.getString("connection_mode"))
                ||!integration.getUid().equals(grant.getString("owner_uid"))
                ||!integration.getUid().equals(grant.getString("recipient_uid")))return false;
        String subject=googleProviderUid(integration);
        if(subject.isEmpty()||!subject.equals(googleProviderUid(host)))return false;
        Object raw=grant.get("scopes");
        if(!(raw instanceof java.util.List))return false;
        java.util.List<?> scopes=(java.util.List<?>)raw;
        return !scopes.isEmpty()&&scopes.size()<=2&&new java.util.HashSet<>(scopes).size()==scopes.size()
                &&java.util.Arrays.asList("profile","progress").containsAll(scopes);
    }
    private boolean alive(){return !activity.isFinishing()&&!activity.isDestroyed() && ProfileIdentity.isParentMode() && (!DigitalStudyIntegrationSession.releaseTestBuild()||DigitalStudyIntegrationSession.configured());}
    private boolean verified(){return DigitalStudyIntegrationSession.verified(auth);}
    private String uid(){FirebaseUser u=auth.getCurrentUser();return u==null?"":u.getUid();}
    private void renderAccount(){
        FirebaseUser user=auth.getCurrentUser();
        account.setText(user==null?"Not signed in":(verified()?"Verified: ":"Verification required: ")+user.getEmail());
    }
    private String validCode(){
        if(!alive()||!verified()){message("Sign in using a verified integration account first.");return null;}
        String value=code.getText().toString().trim();
        if(!value.matches("[a-f0-9]{32}")){message("Enter the full private pairing code.");return null;}return value;
    }
    private DocumentReference link(String value){return db.collection("digital_study_links_v1").document(value);}
    private void checkStatus(){
        String value=validCode();if(value==null)return;
        String expected=uid();
        run(link(value).get(Source.SERVER),document->{
            if(!document.exists()){message("Pairing unavailable.");return;}
            if(!"active".equals(document.getString("status"))){message("Pairing: "+document.getString("status"));return;}
            String owner=document.getString("owner_uid"),student=document.getString("student_id"),recipient=document.getString("recipient_uid");
            if(owner==null||student==null||recipient==null||(owner.equals(recipient)&&!sameAccountGrant(document,auth.getCurrentUser(),FirebaseAuth.getInstance().getCurrentUser()))||(!expected.equals(owner)&&!expected.equals(recipient))){message("Connection identity is invalid.");return;}
            run(db.collection("digital_study_owners_v1").document(owner).collection("students").document(student).collection("access").document(recipient).get(Source.SERVER),
                pointer->message(value.equals(pointer.getString("link_code"))?"Pairing approved. Start test sync explicitly to share supported categories.":"Access pointer unavailable. Pairing cannot be used."));
        });
    }
    private void disconnect(){
        String value=validCode();if(value==null)return;String expected=uid();
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(activity).setTitle("Disconnect pairing?")
                .setMessage("Future app access through this link will stop. Original study data will remain. The same Google account retains ownership of its own already-synced records.")
                .setNegativeButton("Cancel",null).setPositiveButton("Disconnect",(d,w)->{
                    if(!alive()||!expected.equals(uid())||busy||!verified())return;
                    java.util.Map<String,Object> update=new java.util.HashMap<>();update.put("status","revoked");update.put("updated_at",FieldValue.serverTimestamp());
                    run(link(value).update(update),ignored->{synchronized(extendedConfirmLock){extendedAttempt++;DigitalStudySyncWorker.stop(activity,app.getOptions().getProjectId(),expected,value);}code.setText("");message("Disconnected. Cleaning pending local records…");
                        new Thread(()->{
                            boolean cleaned=false;
                            try(DigitalStudyOutbox outbox=new DigitalStudyOutbox(activity.getApplicationContext())){
                                outbox.discardGrant(app.getOptions().getProjectId(),expected,value);cleaned=true;
                            }catch(RuntimeException ignoredError){}
                            final boolean complete=cleaned;
                            activity.runOnUiThread(()->{if(alive()&&expected.equals(uid()))message(complete?"Disconnected. Pending local copies cleared.":"Disconnected on server. Pending local cleanup needs retry.");});
                        },"digital-study-revoke-cleanup").start();});
                }).show();
    }

    private void startSync(){
        String value=validCode();if(value==null)return;
        String owner=uid();FirebaseUser primary=FirebaseAuth.getInstance().getCurrentUser();
        long local=consent.profileId(),created=consent.createdAt();
        if(primary==null||local<=0||created<=0){message("Select the original student first.");return;}
        String primaryUid=primary.getUid(),student=new DigitalStudyIdentityStore(activity).studentId(projectOwner(owner),local,created);
        run(repository.inspect(value),grant->{
            Object scopes=grant.get("scopes");
            if(owner.equals(grant.getString("recipient_uid"))&&!sameAccountGrant(grant,auth.getCurrentUser(),FirebaseAuth.getInstance().getCurrentUser())){
                message("Owner connection requires matching verified Google accounts.");return;
            }
            if(!owner.equals(grant.getString("owner_uid"))||!student.equals(grant.getString("student_id"))||!"active".equals(grant.getString("status"))
                    ||!(scopes instanceof List)||(!((List<?>)scopes).contains("profile")&&!((List<?>)scopes).contains("progress"))){
                message("An active grant for this student with profile/progress permission is required.");return;
            }
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(activity).setTitle("Start test sync?")
                .setMessage("Use synthetic student data only. Approved profile and learning progress will be queued for immediate and periodic background delivery. No scanned documents are included.")
                .setNegativeButton("Cancel",null).setPositiveButton("Start",(d,w)->{
                    FirebaseUser current=FirebaseAuth.getInstance().getCurrentUser();
                    if(!alive()||!owner.equals(uid())||current==null||!primaryUid.equals(current.getUid())||consent.profileId()!=local||consent.createdAt()!=created)return;
                    try{DigitalStudySyncWorker.schedule(activity,app,owner,primaryUid,value,local,created);message("Test sync scheduled. Check Sync status for confirmed uploads.");}
                    catch(RuntimeException e){message("Unable to schedule test sync.");}
                }).show();
        });
    }
    private void startExtended(){
        String value=validCode();if(value==null)return;
        FirebaseUser primary=FirebaseAuth.getInstance().getCurrentUser();
        String owner=uid(),project=app.getOptions().getProjectId();
        long local=consent.profileId(),created=consent.createdAt();
        if(primary==null||local<=0||created<=0){message("Select the original student first.");return;}
        String host=primary.getUid(),student=new DigitalStudyIdentityStore(activity).knownStudentId(projectOwner(owner),local,created);
        if(student==null){message("Approve a pairing for the selected student first.");return;}
        run(repository.inspect(value),grant->{
            Object raw=grant.get("scopes");String recipient=grant.getString("recipient_uid");
            if(!owner.equals(grant.getString("owner_uid"))||!student.equals(grant.getString("student_id"))||
                    !"active".equals(grant.getString("status"))||!(raw instanceof List)||recipient==null||
                    recipient.isEmpty()||recipient.equals(owner)||recipient.contains("/")){
                message("An active verified pairing for this student is required.");return;
            }
            List<?> scopes=(List<?>)raw;
            List<String> allowed=DigitalStudyExtendedStaging.allowedScopes(scopes,scopes);
            if(allowed.isEmpty()){message("No approved extended categories. Check pairing permissions.");return;}
            DigitalStudyExtendedConsentStore.Binding binding=new DigitalStudyExtendedConsentStore.Binding(
                    project,owner,host,value,student,recipient,local,created);
            verifyExtended(binding,allowed,(email,verifiedScopes)->{
                if(!extendedCurrent(binding))return;
                DigitalStudyExtendedConsentDialog.show(activity,consent.studentLabel(),email,verifiedScopes,
                        DigitalStudyExtendedStaging.allowedScopes(verifiedScopes,consent.scopes()),selected->{
                            if(!extendedCurrent(binding)){message("Account or student changed. Review again.");return;}
                            // Re-read the exact active recipient and access pointer after confirmation.
                            verifyExtended(binding,selected,(confirmedEmail,currentScopes)->{
                                if(!extendedCurrent(binding)||!email.equals(confirmedEmail)){
                                    message("Recipient, account or student changed. Review again.");return;
                                }
                                final long attempt;
                                synchronized(extendedConfirmLock){attempt=++extendedAttempt;}
                                new Thread(()->{
                                    String result;
                                    DigitalStudyExtendedConsentStore store=new DigitalStudyExtendedConsentStore(activity.getApplicationContext());
                                    DigitalStudyExtendedConsentStore.Receipt receipt=null;
                                    synchronized(extendedConfirmLock){
                                        try{
                                            if(attempt!=extendedAttempt||!DigitalStudyExtendedLocalSync.accountsMatch(activity,binding))return;
                                            receipt=store.confirm(binding,currentScopes,selected,System.currentTimeMillis());
                                            DigitalStudyExtendedLocalSync.schedule(activity.getApplicationContext(),receipt);
                                            result="Local extended test scheduled. Nothing from these categories is uploaded. Existing profile/progress sync is unchanged.";
                                        }catch(Exception error){
                                            if(receipt!=null)store.revoke(binding);
                                            result="Unable to start local extended test. Confirm again.";
                                        }
                                    }
                                    String finalResult=result;activity.runOnUiThread(()->{
                                        if(alive()&&extendedCurrent(binding))message(finalResult);
                                    });
                                },"digital-study-extended-confirm").start();
                            });
                        });
            });
        });
    }

    private boolean extendedCurrent(DigitalStudyExtendedConsentStore.Binding b){
        FirebaseUser host=FirebaseAuth.getInstance().getCurrentUser();
        return alive()&&verified()&&host!=null&&b.host.equals(host.getUid())&&b.owner.equals(uid())&&
                b.link.equals(code.getText().toString().trim())&&consent.profileId()==b.profile&&consent.createdAt()==b.created;
    }

    private interface ExtendedVerified{void accept(String email,List<String> scopes);}
    private void verifyExtended(DigitalStudyExtendedConsentStore.Binding b,List<String> required,ExtendedVerified confirmed){
        run(repository.inspect(b.link),grant->{
            Object raw=grant.get("scopes");
            if(!extendedCurrent(b)||!"active".equals(grant.getString("status"))||
                    !b.owner.equals(grant.getString("owner_uid"))||!b.student.equals(grant.getString("student_id"))||
                    !b.recipient.equals(grant.getString("recipient_uid"))||!(raw instanceof List)){
                message("Pairing changed. Review again.");return;
            }
            List<?> list=(List<?>)raw;
            List<String> scopes=DigitalStudyExtendedStaging.allowedScopes(list,list);
            if(!scopes.containsAll(DigitalStudyPublicationPolicy.remoteScopes(required))){message("Approved permissions changed. Review again.");return;}
            run(db.collection("digital_study_owners_v1").document(b.owner).collection("students").document(b.student)
                    .collection("access").document(b.recipient).get(Source.SERVER),pointer->{
                if(!extendedCurrent(b)||!b.link.equals(pointer.getString("link_code"))){
                    message("Recipient access unavailable.");return;
                }
                run(link(b.link).collection("requests").document(b.recipient).get(Source.SERVER),request->{
                    String email=request.getString("email");
                    if(!extendedCurrent(b)||!b.recipient.equals(request.getString("uid"))||email==null||email.isEmpty()){
                        message("Verified requester identity unavailable.");return;
                    }
                    confirmed.accept(email,scopes);
                });
            });
        });
    }

    private void pauseSync(){
        String link=validCode();if(link==null)return;
        synchronized(extendedConfirmLock){extendedAttempt++;DigitalStudySyncWorker.stop(activity,app.getOptions().getProjectId(),uid(),link);}
        message("Pause requested. Pending digital changes are retained. In-flight writes may still complete.");
    }
    private void syncStatus(){
        String link=validCode();if(link==null)return;
        String owner=uid(),project=app.getOptions().getProjectId();
        new Thread(()->{
            String result;
            try(DigitalStudyOutbox queue=new DigitalStudyOutbox(activity.getApplicationContext())){
                DigitalStudyOutbox.Summary summary=queue.summary(project,owner,link);
                String last=summary.lastSent==0?"No confirmed upload":java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(summary.lastSent));
                result="Pending: "+summary.pending+" • Blocked: "+summary.blocked+"\nLast confirmed upload: "+last;
            }catch(RuntimeException e){result="Unable to read local sync status.";}
            final String message=result;activity.runOnUiThread(()->{if(alive()&&owner.equals(uid())&&link.equals(code.getText().toString().trim()))message(message);});
        },"digital-study-sync-status").start();
    }

    private void createSameAccountConnection(){
        FirebaseUser user=auth.getCurrentUser(),host=FirebaseAuth.getInstance().getCurrentUser();
        if(!alive()||!verified()||host==null||!host.isEmailVerified()||
                googleProviderUid(user).isEmpty()||!googleProviderUid(user).equals(googleProviderUid(host))){
            message("Sign in to integration with the same verified Google account as Study Saathi.");return;
        }
        final String owner=user.getUid(),hostUid=host.getUid(),subject=googleProviderUid(host);
        final long local=consent.profileId(),created=consent.createdAt();
        final List<String> scopes=new ArrayList<>();
        for(String scope:consent.scopes())if("profile".equals(scope)||"progress".equals(scope))scopes.add(scope);
        if(local<=0||created<=0||scopes.isEmpty()){
            message("Select a student and Profile or Progress permission first.");return;
        }
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(activity)
                .setTitle("Connect your own Google account?")
                .setMessage("Isolated test only. Student: "+consent.studentLabel()+"\nAccount: "+user.getEmail()+
                    "\nPermissions: "+String.join(", ",scopes)+"\nUse synthetic records only. This creates a private owner connection; uploading requires a separate Start test sync action.")
                .setNegativeButton("Cancel",null).setPositiveButton("Connect",(d,w)->{
                    if(!alive()||busy||!owner.equals(uid())||!hostStillMatches(hostUid,subject)||
                            consent.profileId()!=local||consent.createdAt()!=created||!consent.scopes().containsAll(scopes)){
                        message("Account or student selection changed. Review again.");return;
                    }
                    try{
                        String student=new DigitalStudyIdentityStore(activity).studentId(projectOwner(owner),local,created);
                        run(repository.createOwnerLink(student,scopes),value->{
                            code.setText(value);
                            message("Owner connection created. Enter this private code in Family Hub using the same Google account; then start test sync explicitly.");
                        });
                    }catch(RuntimeException error){message("Owner connection unavailable. Check the test rules and account.");}
                }).show();
    }

    private void createInvite(){
        try{
            String owner=uid();List<String> scopes=new ArrayList<>(consent.scopes());
            if(scopes.isEmpty()||consent.profileId()<=0||consent.createdAt()<=0){message("Select a student and at least one permission first.");return;}
            if(DigitalStudyIntegrationSession.releaseTestBuild()){
                scopes.retainAll(java.util.Arrays.asList("profile","progress"));if(scopes.isEmpty()){message("Release pilot permits Profile and Progress only.");return;}
            }
            String student=new DigitalStudyIdentityStore(activity).studentId(projectOwner(owner),consent.profileId(),consent.createdAt());
            run(repository.createInvite(student,scopes),value->{code.setText(value);message("Invite created. Share this private code with the selected Family Hub account; expires in 10 minutes.");});
        }catch(RuntimeException e){message("Unable to create invite. Check student, permissions and login.");}
    }
    private void showRequests(){
        String value=validCode();if(value==null)return;
        try{
            run(repository.listRequests(value),result->{
                List<DocumentSnapshot> rows=new ArrayList<>(result.getDocuments());
                rows.removeIf(row->row.getId().equals(uid())||row.getString("email")==null);
                if(rows.isEmpty()){message("No verified requesters yet.");return;}
                String[] names=new String[rows.size()];
                for(int i=0;i<rows.size();i++)names[i]=rows.get(i).getString("email");
                StudyChoiceDialog.show(activity,"Select verified Family Hub account",names,-1,(d,index)->confirmApproval(value,rows.get(index)));
            });
        }catch(RuntimeException e){message("Cannot load requests. Check invite and account.");}
    }
    private List<String> selectedPilotScopes(){List<String> active=new ArrayList<>(consent.scopes());if(DigitalStudyIntegrationSession.releaseTestBuild())active.retainAll(java.util.Arrays.asList("profile","progress"));return active;}
    private void confirmApproval(String value,DocumentSnapshot request){
        if(!alive()||busy||!verified())return;
        String selectedOwner=uid();long localId=consent.profileId(),createdAt=consent.createdAt();
        List<String> scopes=new ArrayList<>(consent.scopes());
        if(DigitalStudyIntegrationSession.releaseTestBuild())scopes.retainAll(java.util.Arrays.asList("profile","progress"));
        if(localId<=0||createdAt<=0||scopes.isEmpty()){message("Select the original student and permissions.");return;}
        String student=new DigitalStudyIdentityStore(activity).studentId(projectOwner(selectedOwner),localId,createdAt);
        String email=request.getString("email");
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(activity)
                .setTitle("Approve Family Hub connection?")
                .setMessage("Verified account: "+email+"\nPermissions: "+String.join(", ",scopes)+"\nOnly the selected student is approved. No original scan files are shared.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Approve",(d,w)->{
                    if(!alive()||busy||!selectedOwner.equals(uid())||localId!=consent.profileId()||createdAt!=consent.createdAt()
                            ||!scopes.equals(selectedPilotScopes())){message("Account or selection changed. Review again.");return;}
                    try{run(repository.approve(value,request.getId(),student,scopes),ignored->message("Pairing approved. You can start isolated test sync for supported categories."));}
                    catch(RuntimeException e){message("Approval unavailable. Check the original student and permissions.");}
                }).show();
    }
    private String projectOwner(String owner){return DigitalStudyReleaseFixture.namespace(app.getOptions().getProjectId(),owner,DigitalStudyIntegrationSession.releaseTestBuild());}

    private <T> void run(Task<T> task,java.util.function.Consumer<T> success){
        if(!alive()||busy)return;busy=true;setEnabled(false);message("Checking integration service…");
        String expected=uid();
        task.addOnCompleteListener(done->{
            busy=false;if(!alive())return;setEnabled(true);
            if(!expected.isEmpty()&&!expected.equals(uid())){message("Integration account changed. Try again.");return;}
            if(!done.isSuccessful()){message("Request not confirmed. Check network, pairing status and verified account.");return;}
            success.accept(done.getResult());
        });
    }
    private void setEnabled(boolean value){for(MaterialButton b:buttons)b.setEnabled(value);email.setEnabled(value);password.setEnabled(value);code.setEnabled(value);}
    private void message(String value){if(alive())status.setText(value);}
    private int dp(int n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}
    private GradientDrawable background(){GradientDrawable d=new GradientDrawable();d.setColor(activity.getColor(R.color.ss_surface_soft));d.setCornerRadius(dp(12));d.setStroke(dp(1),activity.getColor(R.color.ss_outline));return d;}
    private EditText input(String hint,int inputType){EditText t=new EditText(activity);t.setInputType(inputType);t.setSingleLine(true);t.setTextSize(14);t.setTextColor(activity.getColor(R.color.ss_text_primary));t.setHintTextColor(activity.getColor(R.color.ss_text_secondary));t.setHint(hint);t.setBackground(background());t.setPadding(dp(12),dp(8),dp(12),dp(8));t.setMinHeight(dp(48));return t;}
    private TextView text(String value,int size){TextView t=new TextView(activity);t.setText(value);t.setTextSize(size);t.setTextColor(activity.getColor(R.color.ss_text_primary));return t;}
    private void action(String name,Runnable click){MaterialButton b=new MaterialButton(activity);b.setText(name);b.setAllCaps(false);b.setMinHeight(dp(48));b.setCornerRadius(dp(14));b.setTextColor(activity.getColor(R.color.ss_primary));b.setBackgroundTintList(ColorStateList.valueOf(activity.getColor(R.color.ss_blue_soft)));b.setStrokeWidth(dp(1));b.setStrokeColor(ColorStateList.valueOf(activity.getColor(R.color.ss_outline)));b.setOnClickListener(v->{if(alive()&&!busy)click.run();});buttons.add(b);add(b);}
    private void add(View view){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(5);body.addView(view,lp);}
}
