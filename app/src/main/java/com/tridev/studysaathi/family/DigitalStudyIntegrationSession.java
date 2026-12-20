package com.tridev.studysaathi.family;

import android.content.Context;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreSettings;
import com.google.firebase.firestore.MemoryCacheSettings;
import com.tridev.studysaathi.BuildConfig;

/** Explicit opt-in isolated integration test client. Never changes the default Firebase app. */
public final class DigitalStudyIntegrationSession {
    private static final String NAME="digital-study-integration-v1";
    private static FirebaseApp instance;
    private DigitalStudyIntegrationSession(){}

    public static boolean releaseTestBuild(){return !BuildConfig.DEBUG&&BuildConfig.DIGITAL_STUDY_RELEASE_TEST;}
    private static String googleSubject(FirebaseUser user){
        if(user!=null&&user.isEmailVerified())for(com.google.firebase.auth.UserInfo info:user.getProviderData())
            if("google.com".equals(info.getProviderId())&&info.getUid()!=null)return info.getUid();
        return "";
    }
    private static boolean buildAllowed(){
        if(BuildConfig.DEBUG)return BuildConfig.DIGITAL_STUDY_CONFIGURED;
        try{
            FirebaseUser host=FirebaseAuth.getInstance().getCurrentUser();
            return DigitalStudyReleaseTestGate.permits(false,BuildConfig.DIGITAL_STUDY_CONFIGURED,
                    BuildConfig.DIGITAL_STUDY_RELEASE_TEST,BuildConfig.DIGITAL_STUDY_PROJECT_ID,
                    BuildConfig.DIGITAL_STUDY_TEST_EMAIL_SHA256,host==null?null:host.getEmail(),!googleSubject(host).isEmpty());
        }catch(RuntimeException error){return false;}
    }
    public static boolean configured(){return setupIssue().isEmpty();}
    public static String setupIssue(){
        if(!BuildConfig.DEBUG&&!buildAllowed())return "Release test is disabled or the verified Google tester is not authorized.";
        String field;
        if(!BuildConfig.DIGITAL_STUDY_CONFIGURED)field="DIGITAL_STUDY_ENABLE=true";
        else if(BuildConfig.DIGITAL_STUDY_PROJECT_ID.isEmpty())field="DIGITAL_STUDY_PROJECT_ID";
        else if(!BuildConfig.DIGITAL_STUDY_APP_ID.matches("1:[0-9]+:android:[a-fA-F0-9]+"))field="DIGITAL_STUDY_APP_ID";
        else if(BuildConfig.DIGITAL_STUDY_API_KEY.isEmpty())field="DIGITAL_STUDY_API_KEY";
        else return "";
        return "Check "+field+" in Study Saathi’s local.properties, then rebuild and install the debug APK.";
    }

    // Linking is deliberately separate from integration authorization. It never
    // creates/signs into a host user and cannot bypass buildAllowed().
    private static boolean hasProvider(FirebaseUser user,String provider){
        if(user!=null)for(com.google.firebase.auth.UserInfo info:user.getProviderData())
            if(provider.equals(info.getProviderId()))return true;
        return false;
    }
    private static boolean linkEligible(FirebaseUser user){
        return user!=null && DigitalStudyReleaseTestGate.permitsHostLink(BuildConfig.DEBUG,BuildConfig.DIGITAL_STUDY_CONFIGURED,
                BuildConfig.DIGITAL_STUDY_RELEASE_TEST,BuildConfig.DIGITAL_STUDY_PROJECT_ID,
                BuildConfig.DIGITAL_STUDY_TEST_EMAIL_SHA256,user.getEmail(),hasProvider(user,"password"))
            && BuildConfig.DIGITAL_STUDY_APP_ID.matches("1:[0-9]+:android:[a-fA-F0-9]+")
            && !BuildConfig.DIGITAL_STUDY_API_KEY.isEmpty();
    }
    public static boolean canLinkGoogle(){
        FirebaseUser user=FirebaseAuth.getInstance().getCurrentUser();
        return linkEligible(user)&&!hasProvider(user,"google.com");
    }
    public static boolean canRefreshGoogle(){
        FirebaseUser user=FirebaseAuth.getInstance().getCurrentUser();
        return linkEligible(user)&&hasProvider(user,"google.com");
    }
    private static boolean sameHost(FirebaseUser current,String uid,String email){
        return current!=null && DigitalStudyReleaseTestGate.sameHostIdentity(uid,email,current.getUid(),current.getEmail());
    }
    public static void refreshHostGoogle(androidx.appcompat.app.AppCompatActivity activity,
            java.util.function.BiConsumer<Boolean,String> result){
        FirebaseAuth hostAuth=FirebaseAuth.getInstance();
        FirebaseUser user=hostAuth.getCurrentUser();
        if(!linkEligible(user)){result.accept(false,"Current account is not authorized for this private test.");return;}
        final String uid=user.getUid(),email=user.getEmail();
        user.reload().addOnCompleteListener(activity,reloaded->{
            FirebaseUser fresh=hostAuth.getCurrentUser();
            if(!reloaded.isSuccessful()||!sameHost(fresh,uid,email)){
                result.accept(false,"Account refresh failed. Your existing login remains unchanged.");return;
            }
            if(!hasProvider(fresh,"google.com")||!fresh.isEmailVerified()){
                result.accept(false,"Google linking or email verification is still required. Your existing account is unchanged.");return;
            }
            fresh.getIdToken(true).addOnCompleteListener(activity,token->{
                if(token.isSuccessful()&&sameHost(hostAuth.getCurrentUser(),uid,email)&&configured())
                    result.accept(true,"Google linked and verified. Existing account retained.");
                else result.accept(false,"Account verification could not be completed. Refresh account status and try again.");
            });
        });
    }
    public static void linkHostGoogle(androidx.appcompat.app.AppCompatActivity activity,
            java.util.function.BooleanSupplier screenAllowed,java.util.function.BiConsumer<Boolean,String> result){
        FirebaseAuth hostAuth=FirebaseAuth.getInstance();
        FirebaseUser host=hostAuth.getCurrentUser();
        if(!screenAllowed.getAsBoolean()||!canLinkGoogle()||host==null){
            result.accept(false,"Current account is not eligible for Google linking.");return;
        }
        final String uid=host.getUid(),email=host.getEmail();
        int id=activity.getResources().getIdentifier("default_web_client_id","string",activity.getPackageName());
        if(id==0||!activity.getString(id).endsWith(".apps.googleusercontent.com")){
            result.accept(false,"Google sign-in configuration is missing in the original app project.");return;
        }
        try{
            androidx.credentials.GetCredentialRequest request=new androidx.credentials.GetCredentialRequest.Builder()
                .addCredentialOption(new com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption.Builder(activity.getString(id)).build()).build();
            androidx.credentials.CredentialManager.create(activity).getCredentialAsync(activity,request,
                new android.os.CancellationSignal(),androidx.core.content.ContextCompat.getMainExecutor(activity),
                new androidx.credentials.CredentialManagerCallback<androidx.credentials.GetCredentialResponse,androidx.credentials.exceptions.GetCredentialException>(){
                    @Override public void onResult(androidx.credentials.GetCredentialResponse response){
                        if(activity.isFinishing()||activity.isDestroyed()||!screenAllowed.getAsBoolean())return;
                        FirebaseUser current=hostAuth.getCurrentUser();
                        if(!sameHost(current,uid,email)||!canLinkGoogle()){
                            result.accept(false,"Account changed. Linking cancelled.");return;
                        }
                        try{
                            androidx.credentials.Credential credential=response.getCredential();
                            if(!(credential instanceof androidx.credentials.CustomCredential)
                                ||!com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(credential.getType())){
                                result.accept(false,"Google credential unavailable.");return;
                            }
                            com.google.android.libraries.identity.googleid.GoogleIdTokenCredential google=
                                com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.createFrom(credential.getData());
                            if(!email.equalsIgnoreCase(google.getId())){
                                result.accept(false,"Choose the same email as your current app account. Nothing was linked.");return;
                            }
                            // Do not use signInWithCredential on the existing app.
                            current.linkWithCredential(com.google.firebase.auth.GoogleAuthProvider.getCredential(google.getIdToken(),null))
                                .addOnCompleteListener(activity,done->{
                                    if(!done.isSuccessful()){
                                        Exception error=done.getException();
                                        if(error instanceof com.google.firebase.auth.FirebaseAuthUserCollisionException)
                                            result.accept(false,"Google account is already linked to another Firebase user. No accounts were merged or deleted.");
                                        else if(error instanceof com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException)
                                            result.accept(false,"Firebase requires recent authentication. Your current account is retained.");
                                        else result.accept(false,"Google linking failed. Your current account is retained. Refresh status before retrying.");
                                        return;
                                    }
                                    if(!sameHost(hostAuth.getCurrentUser(),uid,email)||done.getResult()==null
                                         ||!sameHost(done.getResult().getUser(),uid,email)){
                                        result.accept(false,"Account changed. Integration remains blocked.");return;
                                    }
                                    refreshHostGoogle(activity,result);
                                });
                        }catch(Exception error){result.accept(false,"Unable to read Google credential. No account switch performed.");}
                    }
                    @Override public void onError(androidx.credentials.exceptions.GetCredentialException error){
                        if(!activity.isFinishing()&&!activity.isDestroyed())result.accept(false,"Google account selection cancelled or unavailable.");
                    }
                });
        }catch(RuntimeException error){result.accept(false,"Google account selection unavailable.");}
    }

    public static synchronized FirebaseApp open(Context context){
        if(!configured())throw new IllegalStateException("Integration test service is not configured");
        String project=BuildConfig.DIGITAL_STUDY_PROJECT_ID;
        if(project.equals(FirebaseApp.getInstance().getOptions().getProjectId()))
            throw new IllegalStateException("Integration must be isolated from the existing app project");
        if(instance!=null)return instance;
        FirebaseOptions options=new FirebaseOptions.Builder().setProjectId(project)
                .setApplicationId(BuildConfig.DIGITAL_STUDY_APP_ID).setApiKey(BuildConfig.DIGITAL_STUDY_API_KEY).build();
        FirebaseApp app=FirebaseApp.initializeApp(context.getApplicationContext(),options,NAME);
        try {
            FirebaseFirestore.getInstance(app).setFirestoreSettings(new FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build()).build());
            instance=app;return app;
        }catch(RuntimeException error){app.delete();throw error;}
    }
    public static boolean verified(FirebaseAuth auth){
        FirebaseUser user=auth.getCurrentUser();
        if(user==null||!user.isEmailVerified()||user.getEmail()==null)return false;
        if(!releaseTestBuild())return BuildConfig.DEBUG;
        if(!buildAllowed())return false;
        String subject=googleSubject(user);
        return !subject.isEmpty()&&subject.equals(googleSubject(FirebaseAuth.getInstance().getCurrentUser()));
    }
}
