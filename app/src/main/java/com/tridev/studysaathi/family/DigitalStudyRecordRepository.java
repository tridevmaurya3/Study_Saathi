package com.tridev.studysaathi.family;

import com.google.android.gms.tasks.Task;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.*;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Candidate canonical digital-only transport. Not auto-started or bound to production UI.
 * The integration Firebase project must use reviewed matching security rules.
 */
public final class DigitalStudyRecordRepository {
    private final FirebaseAuth auth;
    private final FirebaseFirestore db;

    public DigitalStudyRecordRepository(FirebaseApp integrationApp) {
        auth = FirebaseAuth.getInstance(integrationApp);
        db = FirebaseFirestore.getInstance(integrationApp);
    }
    private FirebaseUser verified() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null || !user.isEmailVerified() || (DigitalStudyIntegrationSession.releaseTestBuild()&&!DigitalStudyIntegrationSession.verified(auth))) throw new IllegalStateException("Verified account required");
        return user;
    }
    private DocumentReference student(String owner, String studentId) {
        if (owner == null || owner.isEmpty() || owner.contains("/") || !DigitalStudyPairingRepository.validId(studentId))
            throw new IllegalArgumentException("Invalid source identity");
        return db.collection("digital_study_owners_v1").document(owner).collection("students").document(studentId);
    }
    private DocumentReference record(String owner, String studentId, String recordId) {
        if (!DigitalStudyPairingRepository.validId(recordId)) throw new IllegalArgumentException("Invalid record ID");
        return student(owner, studentId).collection("records").document(recordId);
    }

    /** Enable a canonical reader pointer only for a server-approved pairing link. */
    public Task<Void> grantAccess(String code) {
        String owner = verified().getUid();
        if (!DigitalStudyPairingRepository.validId(code)) throw new IllegalArgumentException("Invalid code");
        return db.collection(DigitalStudyPairingRepository.COLLECTION).document(code).get(Source.SERVER)
                .continueWithTask(task -> {
                    DocumentSnapshot grant = task.getResult();
                    if (!owner.equals(grant.getString("owner_uid")) || !"active".equals(grant.getString("status")))
                        throw new IllegalStateException("Pairing is not approved");
                    String recipient = grant.getString("recipient_uid");
                    if (recipient == null || recipient.isEmpty() || recipient.contains("/"))
                        throw new IllegalStateException("Invalid recipient");
                    Map<String, Object> pointer = new HashMap<>();
                    pointer.put("link_code", code); pointer.put("updated_at", FieldValue.serverTimestamp());
                    return student(owner, grant.getString("student_id")).collection("access").document(recipient).set(pointer);
                });
    }

    /** Atomic content + manifest transaction, with optimistic revision and same-content deduplication.
     * The caller must keep its local pending change until the returned Task succeeds.
     */
    public Task<Long> publish(String studentId, String recordId, String parentId,
                              String table, Map<String, ?> localRow, long expectedRevision) {
        Map<String, Object> projected = DigitalStudyExportPolicy.project(table, localRow);
        if (projected.isEmpty()) throw new IllegalArgumentException("No approved digital fields");
        String payload = new JSONObject(new TreeMap<>(projected)).toString();
        return write(studentId, recordId, parentId, table, expectedRevision, DigitalStudyTextChunks.encode(payload), false, null, null);
    }

    /** Keep a versioned tombstone so an older offline edit cannot revive a deleted record silently. */
    public Task<Long> delete(String studentId, String recordId, String parentId, String table, long expectedRevision) {
        if (expectedRevision < 1) throw new IllegalArgumentException("No published record");
        return write(studentId, recordId, parentId, table, expectedRevision, null, true, null, null);
    }

    /** Outbox-only path: require the exact owner, active pairing and current reader pointer
     * in the same transaction as the record write. Revocation retries the transaction. */
    Task<Long> publishQueued(String owner, String code, String studentId, String recordId,
                             String parentId, String table, Map<String, ?> row,
                             long expectedRevision, boolean deleted) {
        if(DigitalStudyIntegrationSession.releaseTestBuild()&&(deleted||!DigitalStudyReleaseFixture.matches(table,row)))
            throw new SecurityException("Release test accepts synthetic fixture records only");
        if (!verified().getUid().equals(owner) || !DigitalStudyPairingRepository.validId(code))
            throw new IllegalStateException("Integration account or grant changed");
        if (deleted && expectedRevision < 1) throw new IllegalArgumentException("No published record");
        DigitalStudyTextChunks.Encoded encoded = null;
        if (!deleted) {
            Map<String,Object> projected = DigitalStudyExportPolicy.project(table, row);
            if (projected.isEmpty() || !projected.equals(row))
                throw new IllegalArgumentException("Invalid queued payload");
            encoded = DigitalStudyTextChunks.encode(new JSONObject(new TreeMap<>(projected)).toString());
        }
        return write(studentId, recordId, parentId, table, expectedRevision, encoded, deleted, owner, code);
    }

    private Task<Long> write(String studentId, String recordId, String parentId, String table,
                             long expectedRevision, DigitalStudyTextChunks.Encoded encoded, boolean deleted, String expectedOwner, String grantCode) {
        return write(studentId,recordId,parentId,table,expectedRevision,encoded,deleted,expectedOwner,grantCode,null,null,null);
    }

    /** Extended publication checks the same recipient and consent on every
     * transaction retry. Local pause cannot atomically cancel an in-flight
     * server commit; the caller must not claim it can. */
    Task<Long> publishExtendedQueued(String owner,String code,String studentId,String recipient,String recordId,
            String parentId,String table,Map<String,?> row,long expectedRevision,boolean deleted,
            List<?> consent,java.util.function.BooleanSupplier current){
        if(!DigitalStudyPublicationPolicy.enabled()||current==null||!current.getAsBoolean()
                ||!verified().getUid().equals(owner)||!DigitalStudyPairingRepository.validId(code)
                ||recipient==null||recipient.isEmpty()||recipient.equals(owner)||recipient.contains("/")
                ||!DigitalStudyPublicationPolicy.permits(table,consent,DigitalStudyPublicationPolicy.remoteScopes(consent)))
            throw new SecurityException("Extended publication not authorized");
        if(deleted&&expectedRevision<1)throw new IllegalArgumentException("No published record");
        DigitalStudyTextChunks.Encoded encoded=null;
        if(!deleted){
            Map<String,Object> projected=DigitalStudyExportPolicy.project(table,row);
            if(projected.isEmpty()||!projected.equals(row))throw new IllegalArgumentException("Invalid queued payload");
            encoded=DigitalStudyTextChunks.encode(new JSONObject(new TreeMap<>(projected)).toString());
        }
        return write(studentId,recordId,parentId,table,expectedRevision,encoded,deleted,owner,code,recipient,
                Collections.unmodifiableList(new ArrayList<>(consent)),current);
    }
    private Task<Long> write(String studentId,String recordId,String parentId,String table,long expectedRevision,
            DigitalStudyTextChunks.Encoded encoded,boolean deleted,String expectedOwner,String grantCode,
            String expectedRecipient,List<?> consent,java.util.function.BooleanSupplier currentGuard){
        if(DigitalStudyIntegrationSession.releaseTestBuild()&&(expectedOwner==null||grantCode==null||expectedRecipient!=null||deleted))throw new SecurityException("Release test accepts approved synthetic pilot writes only");
        String owner = verified().getUid();
        String scope = DigitalStudyExportPolicy.scopeFor(table);
        String parentTable = DigitalStudyHierarchy.parentTable(table);
        if (scope.isEmpty() || expectedRevision < 0 || parentId == null || !DigitalStudyPairingRepository.validId(recordId) || recordId.equals(parentId)
                || (!parentId.isEmpty() && !DigitalStudyPairingRepository.validId(parentId))
                || parentTable.isEmpty()!=parentId.isEmpty())
            throw new IllegalArgumentException("Invalid digital record mapping");
        DocumentReference ref = record(owner, studentId, recordId);
        String version = DigitalStudyPairingRepository.newOpaqueId();
        String hash = deleted ? DigitalStudyTextChunks.digest("") : encoded.sha256;
        return db.runTransaction(tx -> {
            if(currentGuard!=null&&!currentGuard.getAsBoolean())throw new SecurityException("Local publication consent changed");
            if (expectedOwner != null) {
                if (!expectedOwner.equals(owner) || !expectedOwner.equals(verified().getUid()))
                    throw new IllegalStateException("Integration account changed");
                DocumentSnapshot grant = tx.get(db.collection(DigitalStudyPairingRepository.COLLECTION).document(grantCode));
                Object scopes = grant.get("scopes");
                String recipient = grant.getString("recipient_uid");
                if (!owner.equals(grant.getString("owner_uid")) || !studentId.equals(grant.getString("student_id"))
                        || !"active".equals(grant.getString("status")) || !(scopes instanceof List)
                        || !((List<?>)scopes).contains(scope) || recipient == null || recipient.isEmpty() || recipient.contains("/")
                        || (owner.equals(recipient)&&!DigitalStudyPairingPanel.sameAccountGrant(grant,auth.getCurrentUser(),FirebaseAuth.getInstance().getCurrentUser())))
                    throw new FirebaseFirestoreException("Digital sharing grant unavailable", FirebaseFirestoreException.Code.PERMISSION_DENIED);
                if(expectedRecipient!=null&&(!expectedRecipient.equals(recipient)||!DigitalStudyPublicationPolicy.permits(table,consent,(List<?>)scopes)
                        ||!((List<?>)scopes).containsAll(DigitalStudyPublicationPolicy.remoteScopes(consent))))
                    throw new FirebaseFirestoreException("Extended sharing grant changed",FirebaseFirestoreException.Code.PERMISSION_DENIED);
                DocumentSnapshot pointer = tx.get(student(owner, studentId).collection("access").document(recipient));
                if (!grantCode.equals(pointer.getString("link_code")))
                    throw new FirebaseFirestoreException("Digital sharing grant replaced", FirebaseFirestoreException.Code.PERMISSION_DENIED);
                if (!deleted) {
                    for(String ancestor=parentTable;!ancestor.isEmpty();ancestor=DigitalStudyHierarchy.parentTable(ancestor)) {
                        if (!((List<?>)scopes).contains(DigitalStudyExportPolicy.scopeFor(ancestor)))
                            throw new FirebaseFirestoreException("Ancestor sharing scope unavailable", FirebaseFirestoreException.Code.PERMISSION_DENIED);
                    }
                }
            }
            // A local receipt is not proof of current remote parent existence.
            // Validate the finite typed ancestor chain in the same transaction.
            if (!deleted) {
                String ancestorId=parentId;
                for(String ancestor=parentTable;!ancestor.isEmpty();ancestor=DigitalStudyHierarchy.parentTable(ancestor)) {
                    DocumentSnapshot parent=tx.get(record(owner,studentId,ancestorId));
                    if (!parent.exists() || !Boolean.FALSE.equals(parent.getBoolean("deleted"))
                            || !ancestor.equals(parent.getString("table"))
                            || !DigitalStudyExportPolicy.scopeFor(ancestor).equals(parent.getString("scope"))
                            || requiredLong(parent,"revision")<1)
                        throw new FirebaseFirestoreException("Digital ancestor unavailable",FirebaseFirestoreException.Code.FAILED_PRECONDITION);
                    ancestorId=parent.getString("parent_id");
                    if (ancestorId==null || DigitalStudyHierarchy.parentTable(ancestor).isEmpty()!=ancestorId.isEmpty()
                            || (!ancestorId.isEmpty()&&!DigitalStudyPairingRepository.validId(ancestorId)))
                        throw new IllegalStateException("Digital ancestor mapping mismatch");
                }
            }
            DocumentSnapshot current = tx.get(ref);
            long revision = current.exists() ? requiredLong(current, "revision") : 0;
            if (current.exists() && (!table.equals(current.getString("table"))
                    || !scope.equals(current.getString("scope")) || !parentId.equals(current.getString("parent_id"))))
                throw new IllegalStateException("Record identity mismatch");
            if(currentGuard!=null&&!currentGuard.getAsBoolean())throw new SecurityException("Local publication consent changed");
            if(expectedRecipient!=null){
                if(current.exists()&&revision<1)throw new IllegalStateException("Invalid existing revision");
                DigitalStudyRevisionFence.Decision decision=DigitalStudyRevisionFence.decide(expectedRevision,revision,
                        current.exists()?current.getBoolean("deleted"):null,deleted,
                        current.exists()&&hash.equals(current.getString("sha256")));
                if(decision==DigitalStudyRevisionFence.Decision.ACKNOWLEDGE)return revision;
                if(decision==DigitalStudyRevisionFence.Decision.CONFLICT)
                    throw new FirebaseFirestoreException("Digital record revision conflict",FirebaseFirestoreException.Code.ABORTED);
            }else{
                // Preserve the established profile/progress pilot contract.
                if (current.exists() && deleted == Boolean.TRUE.equals(current.getBoolean("deleted"))
                        && hash.equals(current.getString("sha256"))) return revision;
                if (revision != expectedRevision || (deleted && revision == 0))
                    throw new FirebaseFirestoreException("Digital record revision conflict", FirebaseFirestoreException.Code.ABORTED);
            }
            Map<String, Object> manifest = new HashMap<>();
            manifest.put("table", table); manifest.put("scope", scope); manifest.put("parent_id", parentId);
            manifest.put("revision", revision + 1); manifest.put("version", version);
            manifest.put("chunk_count", deleted ? 0 : encoded.chunks.size());
            manifest.put("byte_count", deleted ? 0 : encoded.byteCount);
            manifest.put("sha256", hash); manifest.put("deleted", deleted);
            manifest.put("updated_at", FieldValue.serverTimestamp());
            // Remove only chunks named by this exact previous manifest. An
            // interrupted transaction leaves the complete old version intact.
            if(expectedRecipient!=null && current.exists() && Boolean.FALSE.equals(current.getBoolean("deleted"))){
                String previous=current.getString("version");
                long count=requiredLong(current,"chunk_count");
                if(!DigitalStudyPairingRepository.validId(previous)||version.equals(previous)
                        ||count<1||count>DigitalStudyTextChunks.MAX_CHUNKS)
                    throw new IllegalStateException("Invalid previous digital version");
                for(int i=0;i<count;i++)
                    tx.delete(ref.collection("chunks").document(chunkId(previous,i)));
            }
            tx.set(ref, manifest);
            if (!deleted) for (int i = 0; i < encoded.chunks.size(); i++) {
                Map<String, Object> part = new HashMap<>();
                part.put("version", version); part.put("index", i); part.put("content", encoded.chunks.get(i));
                tx.set(ref.collection("chunks").document(chunkId(version, i)), part);
            }
            return revision + 1;
        });
    }

    /** Remove an obsolete version only after its replacement was committed. Rules deny current-chunk deletion. */
    public Task<Void> pruneVersion(String studentId, String recordId, String obsoleteVersion) {
        String owner = verified().getUid();
        if (!DigitalStudyPairingRepository.validId(obsoleteVersion))
            throw new IllegalArgumentException("Invalid digital version");
        DocumentReference ref = record(owner, studentId, recordId);
        return ref.collection("chunks").whereEqualTo("version", obsoleteVersion)
                .limit(DigitalStudyTextChunks.MAX_CHUNKS + 1L).get(Source.SERVER)
                .continueWithTask(task -> {
                    QuerySnapshot old = task.getResult();
                    if (old.getMetadata().isFromCache() || old.getMetadata().hasPendingWrites()
                            || old.size() > DigitalStudyTextChunks.MAX_CHUNKS)
                        throw new IllegalArgumentException("Unexpected obsolete version size");
                    WriteBatch batch = db.batch();
                    for (DocumentSnapshot part : old.getDocuments()) batch.delete(part.getReference());
                    return batch.commit();
                });
    }

    private static long requiredLong(DocumentSnapshot doc, String key) {
        Long value = doc.getLong(key);
        if (value == null) throw new IllegalArgumentException("Invalid digital manifest");
        return value;
    }
    private static String chunkId(String version, int index) {
        return String.format(Locale.ROOT, "%s_%02d", version, index);
    }

    /** Real-time manifest subscription. Ignore cached events; UI must clear on error/revocation. */
    public ListenerRegistration observe(String owner, String studentId, String scope, EventListener<QuerySnapshot> listener) {
        verified();
        DigitalStudyPairingRepository.validateScopes(Collections.singletonList(scope));
        return student(owner, studentId).collection("records").whereEqualTo("scope", scope)
                .addSnapshotListener(MetadataChanges.INCLUDE, (snapshot, error) -> {
                    if (error != null) listener.onEvent(null, error);
                    else if (snapshot != null && !snapshot.getMetadata().isFromCache()
                            && !snapshot.getMetadata().hasPendingWrites()) listener.onEvent(snapshot, null);
                });
    }

    /** Read current version only, from the server. Return empty for a tombstone.
     * Never render until checksum and current revision have both been verified.
     */
    public Task<Map<String, Object>> read(String owner, String studentId, String recordId) {
        verified();
        DocumentReference ref = record(owner, studentId, recordId);
        return ref.get(Source.SERVER).continueWithTask(manifestTask -> {
            DocumentSnapshot manifest = manifestTask.getResult();
            if (!manifest.exists() || manifest.getMetadata().isFromCache() || manifest.getMetadata().hasPendingWrites())
                throw new IllegalArgumentException("Record unavailable");
            if (Boolean.TRUE.equals(manifest.getBoolean("deleted")))
                return com.google.android.gms.tasks.Tasks.forResult(Collections.<String,Object>emptyMap());
            String version = manifest.getString("version");
            String table = manifest.getString("table");
            long revision = requiredLong(manifest, "revision");
            long countLong = requiredLong(manifest, "chunk_count"), bytesLong = requiredLong(manifest, "byte_count");
            if (!Boolean.FALSE.equals(manifest.getBoolean("deleted")) || revision < 1
                    || !DigitalStudyPairingRepository.validId(version) || countLong < 1
                    || countLong > DigitalStudyTextChunks.MAX_CHUNKS || bytesLong < 1
                    || bytesLong > DigitalStudyTextChunks.MAX_RECORD_BYTES
                    || !DigitalStudyExportPolicy.scopeFor(table).equals(manifest.getString("scope")))
                throw new IllegalArgumentException("Invalid digital record manifest");
            int count = (int)countLong;
            return ref.collection("chunks").whereEqualTo("version", version)
                .limit(count + 1L).get(Source.SERVER)
                    .continueWithTask(chunksTask -> {
                        QuerySnapshot chunks = chunksTask.getResult();
                        if (chunks.getMetadata().isFromCache() || chunks.getMetadata().hasPendingWrites() || chunks.size() != count)
                            throw new IllegalArgumentException("Incomplete digital record");
                        List<String> parts = new ArrayList<>(Collections.nCopies(count, null));
                        for (DocumentSnapshot part : chunks.getDocuments()) {
                            long index = requiredLong(part, "index");
                            if (part.getMetadata().isFromCache() || part.getMetadata().hasPendingWrites()
                                    || !version.equals(part.getString("version")) || index < 0 || index >= count || !chunkId(version, (int) index).equals(part.getId())
                                    || parts.get((int) index) != null) throw new IllegalArgumentException("Invalid digital chunk");
                            parts.set((int)index, part.getString("content"));
                        }
                        String json = DigitalStudyTextChunks.decode(parts, (int)bytesLong, manifest.getString("sha256"));
                        JSONObject object = new JSONObject(json);
                        Map<String,Object> raw = new HashMap<>();
                        Iterator<String> keys = object.keys();
                        while (keys.hasNext()) { String key=keys.next(); raw.put(key,object.get(key)); }
                        Map<String,Object> checked = DigitalStudyExportPolicy.project(table, raw);
                        if (!checked.equals(raw)) throw new IllegalArgumentException("Unapproved digital payload");
                        return ref.get(Source.SERVER).continueWith(latestTask -> {
                            DocumentSnapshot latest = latestTask.getResult();
                            if (!latest.exists() || latest.getMetadata().isFromCache() || latest.getMetadata().hasPendingWrites()
                                    || !manifest.getData().equals(latest.getData()))
                                throw new IllegalStateException("Digital record changed; read again");
                            return checked;
                        });
                    });
        });
    }
}

