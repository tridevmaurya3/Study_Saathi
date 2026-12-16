package com.tridev.studysaathi.ui;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

/** Parent mode is tied to the verified account, never to an active student. */
public final class ProfileIdentity {
    public static final String EXTRA_PARENT_CONTEXT = "study_parent_context";
    private static String parentUid;
    private static boolean listening;
    private ProfileIdentity() {}
    public static void enterVerifiedParent() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        parentUid = user == null ? null : user.getUid();
        if (!listening) {
            listening = true;
            FirebaseAuth.getInstance().addAuthStateListener(auth -> {
                FirebaseUser current = auth.getCurrentUser();
                if (parentUid != null && (current == null || !parentUid.equals(current.getUid()))) leaveParent();
            });
        }
    }
    public static void leaveParent() { parentUid = null; }
    public static boolean isVerifiedParent(String uid) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return uid != null && uid.equals(parentUid) && user != null && uid.equals(user.getUid());
    }
    public static boolean isParentContext(android.app.Activity activity) {
        return isParentMode() || activity.getIntent().getBooleanExtra(EXTRA_PARENT_CONTEXT, false);
    }
    public static boolean isParentMode() {
        return isVerifiedParent(parentUid);
    }
}
