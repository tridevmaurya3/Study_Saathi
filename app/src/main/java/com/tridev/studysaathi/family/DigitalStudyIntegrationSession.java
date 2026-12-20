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
    public static boolean configured(){return setupIssue().isEmpty();}
    public static String setupIssue(){
        if(!BuildConfig.DEBUG)return "Pairing requires the debug version of Study Saathi.";
        String field;
        if(!BuildConfig.DIGITAL_STUDY_CONFIGURED)field="DIGITAL_STUDY_ENABLE=true";
        else if(BuildConfig.DIGITAL_STUDY_PROJECT_ID.isEmpty())field="DIGITAL_STUDY_PROJECT_ID";
        else if(!BuildConfig.DIGITAL_STUDY_APP_ID.matches("1:[0-9]+:android:[a-fA-F0-9]+"))field="DIGITAL_STUDY_APP_ID";
        else if(BuildConfig.DIGITAL_STUDY_API_KEY.isEmpty())field="DIGITAL_STUDY_API_KEY";
        else return "";
        return "Check "+field+" in Study Saathi’s local.properties, then rebuild and install the debug APK.";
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
        return user!=null && user.isEmailVerified() && user.getEmail()!=null;
    }
}
