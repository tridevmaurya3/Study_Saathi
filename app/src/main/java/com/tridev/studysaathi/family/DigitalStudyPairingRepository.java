package com.tridev.studysaathi.family;

import com.google.android.gms.tasks.Task;
import com.google.firebase.FirebaseApp;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.Source;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Phase 2 pairing client. Not wired to production UI until candidate rules are validated.
 * Both clients must authenticate in the same integration Firebase project.
 * This API does not grant or transfer educational records.
 */
public final class DigitalStudyPairingRepository {
    static final String COLLECTION = "digital_study_links_v1";
    private static final long INVITE_TTL_MS = 10 * 60 * 1000L;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Set<String> SCOPES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "profile", "curriculum", "digital_content", "progress", "quiz_results")));
    private final FirebaseAuth auth;
    private final FirebaseFirestore db;

    public DigitalStudyPairingRepository(FirebaseApp integrationApp) {
        auth = FirebaseAuth.getInstance(integrationApp);
        db = FirebaseFirestore.getInstance(integrationApp);
    }

    // Persist an opaque random ID in the source app's student mapping, not a local row ID.
    public static String newOpaqueId() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        char[] result = new char[32];
        String hex = "0123456789abcdef";
        for (int i = 0; i < bytes.length; i++) {
            result[i * 2] = hex.charAt((bytes[i] & 0xff) >>> 4);
            result[i * 2 + 1] = hex.charAt(bytes[i] & 0x0f);
        }
        return new String(result);
    }

    public static boolean validId(String id) { return id != null && id.matches("[a-f0-9]{32}"); }

    static List<String> validateScopes(List<String> scopes) {
        if (scopes == null || scopes.isEmpty() || scopes.size() > SCOPES.size()
                || !SCOPES.containsAll(scopes) || new HashSet<>(scopes).size() != scopes.size())
            throw new IllegalArgumentException("Specify unique explicit sharing scopes");
        return new ArrayList<>(scopes);
    }

    private FirebaseUser verified() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null || !user.isEmailVerified() || user.getEmail() == null ||
                (DigitalStudyIntegrationSession.releaseTestBuild()&&!DigitalStudyIntegrationSession.verified(auth)))
            throw new IllegalStateException("Sign in with a verified integration account");
        return user;
    }

    private DocumentReference link(String code) {
        if (!validId(code)) throw new IllegalArgumentException("Invalid pairing code");
        return db.collection(COLLECTION).document(code);
    }

    public Task<String> createInvite(String opaqueStudentId, List<String> scopes) {
        FirebaseUser user = verified();
        if (!validId(opaqueStudentId)) throw new IllegalArgumentException("Invalid student ID");
        String code = newOpaqueId();
        Map<String, Object> data = new HashMap<>();
        data.put("owner_uid", user.getUid());
        data.put("student_id", opaqueStudentId);
        data.put("scopes", validateScopes(scopes));
        data.put("status", "pending");
        data.put("recipient_uid", "");
        data.put("created_at", FieldValue.serverTimestamp());
        data.put("updated_at", FieldValue.serverTimestamp());
        data.put("expires_at", new Timestamp(new Date(System.currentTimeMillis() + INVITE_TTL_MS)));
        return link(code).set(data).continueWith(task -> {
            if (!task.isSuccessful()) throw task.getException();
            return code;
        });
    }

    /** Owner connection, separate from invitation/recipient approval. No upload here. */
    public Task<String> createOwnerLink(String opaqueStudentId,List<String> requestedScopes){
        FirebaseUser user=verified();
        List<String> scopes=validateScopes(requestedScopes);
        if(!validId(opaqueStudentId)||!Arrays.asList("profile","progress").containsAll(scopes))
            throw new IllegalArgumentException("Owner pilot supports profile and progress only");
        String owner=user.getUid(),code=newOpaqueId();
        Map<String,Object> data=new HashMap<>();
        data.put("owner_uid",owner);data.put("recipient_uid",owner);data.put("student_id",opaqueStudentId);
        data.put("connection_mode","same_account");data.put("scopes",scopes);data.put("status","active");
        data.put("created_at",FieldValue.serverTimestamp());data.put("updated_at",FieldValue.serverTimestamp());
        data.put("expires_at",FieldValue.serverTimestamp());
        DocumentReference pointer=db.collection("digital_study_owners_v1").document(owner)
                .collection("students").document(opaqueStudentId).collection("access").document(owner);
        Map<String,Object> access=new HashMap<>();
        access.put("link_code",code);access.put("updated_at",FieldValue.serverTimestamp());
        // The candidate rules require both documents in one atomic operation.
        return db.runTransaction(tx->{
            if(!owner.equals(verified().getUid()))throw new IllegalStateException("Account changed");
            tx.set(link(code),data);tx.set(pointer,access);return code;
        });
    }

    // The invite is write-only to the recipient until the source owner explicitly approves.
    public Task<Void> requestLink(String code) {
        FirebaseUser user = verified();
        Map<String, Object> request = new HashMap<>();
        request.put("uid", user.getUid());
        request.put("email", user.getEmail());
        request.put("requested_at", FieldValue.serverTimestamp());
        return link(code).collection("requests").document(user.getUid()).set(request);
    }

    public Task<QuerySnapshot> listRequests(String code) {
        verified();
        return link(code).collection("requests").orderBy("requested_at", Query.Direction.ASCENDING).get(Source.SERVER);
    }

    public Task<DocumentSnapshot> inspect(String code) {
        verified();
        return link(code).get(Source.SERVER);
    }

    /** Approve exactly the chosen requester and create the reader pointer atomically. */
    public Task<Void> approve(String code, String recipient, String expectedStudent, List<String> expectedScopes) {
        String owner = verified().getUid();
        List<String> scopes = validateScopes(expectedScopes);
        if (recipient == null || recipient.isEmpty() || recipient.contains("/") || owner.equals(recipient)
                || !validId(expectedStudent)) throw new IllegalArgumentException("Select a different verified requester");
        DocumentReference ref = link(code);
        return db.runTransaction(tx -> {
            if (!owner.equals(verified().getUid())) throw new IllegalStateException("Account changed");
            DocumentSnapshot grant = tx.get(ref);
            Object rawScopes = grant.get("scopes");
            if (!owner.equals(grant.getString("owner_uid")) || !expectedStudent.equals(grant.getString("student_id"))
                    || !"pending".equals(grant.getString("status")) || !(rawScopes instanceof List)
                    || !new HashSet<>((List<?>)rawScopes).equals(new HashSet<>(scopes)))
                throw new IllegalStateException("Student, permissions or invite changed");
            DocumentSnapshot request = tx.get(ref.collection("requests").document(recipient));
            if (!recipient.equals(request.getString("uid"))) throw new IllegalStateException("Requester unavailable");
            DocumentReference pointer = db.collection("digital_study_owners_v1").document(owner)
                    .collection("students").document(expectedStudent).collection("access").document(recipient);
            Map<String,Object> update = new HashMap<>();
            update.put("status", "active");update.put("recipient_uid", recipient);update.put("updated_at", FieldValue.serverTimestamp());
            Map<String,Object> access = new HashMap<>();
            access.put("link_code", code);access.put("updated_at", FieldValue.serverTimestamp());
            tx.update(ref, update);tx.set(pointer, access);
            return null;
        });
    }

    public Task<Void> revoke(String code) {
        verified();
        Map<String, Object> update = new HashMap<>();
        update.put("status", "revoked");
        update.put("updated_at", FieldValue.serverTimestamp());
        return link(code).update(update);
    }
}
