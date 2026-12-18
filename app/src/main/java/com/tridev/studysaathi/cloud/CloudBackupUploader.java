package com.tridev.studysaathi.cloud;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.FirebaseAuth;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import android.os.Handler;
import android.os.Looper;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class CloudBackupUploader {

    private static final String COLLECTION_USERS =
            "users";

    private static final String COLLECTION_CLOUD_BACKUPS =
            "cloud_backups";

    private static final String COLLECTION_CHUNKS =
            "chunks";

    private static final String LATEST_BACKUP_DOCUMENT =
            "latest";

    private static final String APP_PACKAGE =
            "com.tridev.studysaathi";

    private static final String STATUS_COMPLETE =
            "complete";

    private static final String LEGACY_PAYLOAD_FORMAT =
            "study_saathi_compressed_cloud_backup";

    private static final int LEGACY_PAYLOAD_FORMAT_VERSION =
            1;

    private static final String GENERATIONS = "generations";
    private static final long ABANDONED_AGE_MS = 24L * 60L * 60L * 1000L;
    private static final ExecutorService TRANSFERS = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static <T> T await(Task<T> task) throws Exception {
        return Tasks.await(task, 120, TimeUnit.SECONDS);
    }
    private static String id(DocumentSnapshot snapshot) {
        return snapshot.exists() ? snapshot.getString("backup_id") : null;
    }
    private static void requireAccount(String uid) {
        FirebaseUser user=FirebaseAuth.getInstance().getCurrentUser();
        if(user==null||!user.isEmailVerified()||!uid.equals(user.getUid()))
            throw new IllegalStateException("Cloud account changed during backup operation.");
    }
    /** A legacy manifest has its chunks under latest; v2 points to an immutable generation. */
    public static DocumentReference chunkParent(DocumentReference latest, DocumentSnapshot metadata) {
        String storage=metadata.getString("chunk_storage");
        if(!CloudBackupLimits.usesGeneration(storage))return latest;
        String id=metadata.getString("backup_id");
        if(!CloudBackupLimits.safeGenerationId(id))throw new IllegalArgumentException("Invalid backup generation ID.");
        return latest.collection(GENERATIONS).document(id);
    }

    private final FirebaseFirestore firestore;

    public CloudBackupUploader() {
        firestore =
                FirebaseFirestore.getInstance();
    }

    public void deleteLatestBackup(
            @NonNull FirebaseUser firebaseUser, @NonNull DeleteCallback callback) {
        Exception error=validateVerifiedUser(firebaseUser);
        if(error!=null){callback.onError(error);return;}
        String uid=firebaseUser.getUid();
        TRANSFERS.execute(()->{
            try {
                requireAccount(uid);
                DocumentReference latest=getLatestBackupReference(uid);
                DocumentSnapshot before=await(latest.get(Source.SERVER));
                String expected=id(before);
                QuerySnapshot generations=await(latest.collection(GENERATIONS).get(Source.SERVER));
                // Snapshot the legacy docs before removing the manifest; other devices may be uploading.
                QuerySnapshot legacy=await(latest.collection(COLLECTION_CHUNKS).get(Source.SERVER));
                requireAccount(uid);
                await(firestore.runTransaction(transaction->{
                    requireAccount(uid);
                    DocumentSnapshot current=transaction.get(latest);
                    if(!Objects.equals(expected,id(current)))throw new IllegalStateException("Cloud backup changed; retry deletion.");
                    transaction.delete(latest);
                    return null;
                }));
                deleteChunkDocuments(legacy.getDocuments(),uid);
                for(DocumentSnapshot generation:generations.getDocuments())
                    deleteGeneration(generation.getReference(),generation.getLong("chunk_count"),uid);
                MAIN.post(callback::onSuccess);
            } catch(Exception failure){MAIN.post(()->callback.onError(failure));}
        });
    }

    private void deleteChunkDocuments(List<DocumentSnapshot> documents,String uid)throws Exception {
        for(int offset=0;offset<documents.size();offset+=CloudBackupLimits.CHUNKS_PER_BATCH){
            requireAccount(uid);WriteBatch batch=firestore.batch();
            int end=CloudBackupLimits.endOfBatch(offset,documents.size());
            for(int i=offset;i<end;i++)batch.delete(documents.get(i).getReference());
            await(batch.commit());
        }
    }
    private void deleteGeneration(DocumentReference generation,Long count,String uid)throws Exception {
        // Claim deletion atomically against publication. A late uploader must not publish a removed generation.
        DocumentReference latest=generation.getParent().getParent();
        requireAccount(uid);
        Boolean claimed=await(firestore.runTransaction(transaction->{
            requireAccount(uid);
            DocumentSnapshot current=transaction.get(latest);
            DocumentSnapshot marker=transaction.get(generation);
            if(generation.getId().equals(id(current)))return false;
            if(marker.exists())transaction.update(generation,"deleting",true);
            return true;
        }));
        if(!Boolean.TRUE.equals(claimed))return;
        if(count!=null&&count>0&&count<=CloudBackupLimits.MAX_CHUNKS){
            int n=count.intValue();
            for(int offset=0;offset<n;offset+=CloudBackupLimits.CHUNKS_PER_BATCH){
                requireAccount(uid);WriteBatch batch=firestore.batch();
                for(int i=offset;i<CloudBackupLimits.endOfBatch(offset,n);i++)
                    batch.delete(generation.collection(COLLECTION_CHUNKS).document(createChunkDocumentId(i)));
                await(batch.commit());
            }
        }else{
            QuerySnapshot chunks=await(generation.collection(COLLECTION_CHUNKS).get(Source.SERVER));
            deleteChunkDocuments(chunks.getDocuments(),uid);
        }
        requireAccount(uid);await(generation.delete());
    }

    /**
     * Keeps support for the existing compressed but
     * unencrypted cloud payload.
     *
     * This method remains available so the current
     * CloudAccountActivity continues compiling until
     * encrypted upload is activated in the next step.
     */
    public void uploadLatestBackup(
            @NonNull FirebaseUser firebaseUser,
            @NonNull CloudBackupPayloadBuilder
                    .CloudBackupPayload payload,
            @NonNull UploadCallback callback
    ) {
        uploadRegular(firebaseUser,payload,false,callback);
    }

    /** Scheduled regular upload must not retire a protected encrypted backup. */
    public void uploadLatestRegularBackup(@NonNull FirebaseUser firebaseUser,
            @NonNull CloudBackupPayloadBuilder.CloudBackupPayload payload,@NonNull UploadCallback callback){
        uploadRegular(firebaseUser,payload,true,callback);
    }

    private void uploadRegular(@NonNull FirebaseUser firebaseUser,
            @NonNull CloudBackupPayloadBuilder.CloudBackupPayload payload,boolean preserveEncrypted,@NonNull UploadCallback callback){
        Exception accountError =
                validateVerifiedUser(
                        firebaseUser
                );

        if (accountError != null) {
            callback.onError(
                    accountError
            );

            return;
        }

        PreparedUpload preparedUpload;

        try {
            preparedUpload =
                    createLegacyPreparedUpload(
                            firebaseUser,
                            payload
                    );

        } catch (Exception exception) {
            callback.onError(
                    exception
            );

            return;
        }

        loadExistingChunksAndUpload(
                firebaseUser,
                preparedUpload,
                preserveEncrypted,
                callback
        );
    }

    /**
     * Uploads an AES-256-GCM encrypted cloud payload.
     *
     * The passphrase itself is never passed to this
     * uploader. It receives only ciphertext, salt, IV
     * and non-secret encryption metadata.
     */
    public void uploadLatestEncryptedBackup(
            @NonNull FirebaseUser firebaseUser,
            @NonNull EncryptedCloudBackupPayloadBuilder
                    .EncryptedCloudBackupPayload payload,
            @NonNull UploadCallback callback
    ) {
        Exception accountError =
                validateVerifiedUser(
                        firebaseUser
                );

        if (accountError != null) {
            callback.onError(
                    accountError
            );

            return;
        }

        if (!firebaseUser.getUid().equals(
                payload.getOwnerUserId()
        )) {
            callback.onError(
                    new IllegalStateException(
                            "Encrypted cloud backup owner "
                                    + "does not match the "
                                    + "signed-in account."
                    )
            );

            return;
        }

        PreparedUpload preparedUpload;

        try {
            preparedUpload =
                    createEncryptedPreparedUpload(
                            firebaseUser,
                            payload
                    );

        } catch (Exception exception) {
            callback.onError(
                    exception
            );

            return;
        }

        loadExistingChunksAndUpload(
                firebaseUser,
                preparedUpload,
                false,
                callback
        );
    }

    /**
     * Reads metadata for the currently stored latest
     * backup directly from the Firestore server.
     *
     * Both older unencrypted backups and future
     * encrypted backups are supported.
     */
    public void loadLatestBackupMetadata(
            @NonNull FirebaseUser firebaseUser,
            @NonNull MetadataCallback callback
    ) {
        String userId =
                firebaseUser.getUid();

        if (userId.trim().isEmpty()) {
            callback.onError(
                    new IllegalStateException(
                            "Firebase user ID is unavailable."
                    )
            );

            return;
        }

        getLatestBackupReference(
                userId
        )
                .get(Source.SERVER)
                .addOnSuccessListener(
                        documentSnapshot -> {
                            if (!documentSnapshot.exists()) {
                                callback.onLoaded(null);

                                return;
                            }

                            try {
                                callback.onLoaded(
                                        createMetadata(
                                                documentSnapshot
                                        )
                                );

                            } catch (Exception exception) {
                                callback.onError(
                                        exception
                                );
                            }
                        }
                )
                .addOnFailureListener(
                        callback::onError
                );
    }

    private void loadExistingChunksAndUpload(
            @NonNull FirebaseUser firebaseUser,
            @NonNull PreparedUpload payload,boolean preserveEncrypted,
            @NonNull UploadCallback callback) {
        String uid=firebaseUser.getUid();
        TRANSFERS.execute(()->{
            DocumentReference latest=getLatestBackupReference(uid);
            DocumentReference generation=null;
            try {
                requireAccount(uid);
                if(!CloudBackupLimits.safeGenerationId(payload.backupId)
                        ||!CloudBackupLimits.validCount(payload.chunkDocuments.size()))
                    throw new IllegalArgumentException("Invalid cloud backup generation.");
                DocumentSnapshot before=await(latest.get(Source.SERVER));
                String expected=id(before);
                if(preserveEncrypted&&Boolean.TRUE.equals(before.getBoolean("is_client_side_encrypted")))
                    throw new IllegalStateException("Protected cloud backup requires manual replacement.");
                // Never modify an already published generation, even when a caller retries the same payload.
                if(payload.backupId.equals(expected)){
                    throw new IllegalStateException("This backup was already published. Create a new backup.");
                }
                generation=latest.collection(GENERATIONS).document(payload.backupId);
                Map<String,Object> stage=new HashMap<>();
                stage.put("owner_uid",uid);
                stage.put("backup_id",payload.backupId);
                stage.put("chunk_count",payload.chunkDocuments.size());
                stage.put("created_at",FieldValue.serverTimestamp());
                await(generation.set(stage));
                for(int offset=0;offset<payload.chunkDocuments.size();offset+=CloudBackupLimits.CHUNKS_PER_BATCH){
                    requireAccount(uid);
                    WriteBatch batch=firestore.batch();
                    int end=CloudBackupLimits.endOfBatch(offset,payload.chunkDocuments.size());
                    for(int i=offset;i<end;i++)
                        batch.set(generation.collection(COLLECTION_CHUNKS).document(createChunkDocumentId(i)),payload.chunkDocuments.get(i));
                    await(batch.commit());
                }
                // Acknowledged writes alone are not sufficient for deleting the old backup.
                // Read all staged chunks from the server and compare their content and identity.
                verifyStagedGeneration(generation,uid,payload);
                requireAccount(uid);
                long uploadedAt=System.currentTimeMillis();
                Map<String,Object> metadata=new HashMap<>(payload.metadata);
                metadata.put("chunk_storage",CloudBackupLimits.GENERATION_STORAGE);
                metadata.put("uploaded_at",FieldValue.serverTimestamp());
                metadata.put("uploaded_at_client",uploadedAt);
                // Only the small manifest is committed atomically after every chunk has an acknowledged server write.
                final DocumentReference stagedGeneration=generation;
                await(firestore.runTransaction(transaction->{
                    requireAccount(uid);
                    DocumentSnapshot current=transaction.get(latest);
                    DocumentSnapshot marker=transaction.get(stagedGeneration);
                    if(!marker.exists()||Boolean.TRUE.equals(marker.getBoolean("deleting")))
                        throw new IllegalStateException("Backup generation was removed; create a new backup.");
                    if(!Objects.equals(expected,id(current)))throw new IllegalStateException("Another device published a newer backup. Previous backup was kept.");
                    if(preserveEncrypted&&Boolean.TRUE.equals(current.getBoolean("is_client_side_encrypted")))
                        throw new IllegalStateException("Protected cloud backup requires manual replacement.");
                    // Record the retired generation in the same transaction as the new manifest.
                    // A later cleanup can retry after interruption without guessing from filenames.
                    DocumentReference retired=null;
                    DocumentSnapshot retiredMarker=null;
                    if(CloudBackupLimits.usesGeneration(current.getString("chunk_storage"))&&CloudBackupLimits.safeGenerationId(expected)){
                        retired=latest.collection(GENERATIONS).document(expected);
                        retiredMarker=transaction.get(retired);
                    }
                    transaction.set(latest,metadata);
                    if(retiredMarker!=null&&retiredMarker.exists())transaction.update(retired,"superseded",true);
                    return null;
                }));
                // Confirm the newly committed manifest from the server before any old data is removed.
                // Cleanup failures never roll back a verified publication.
                boolean cleanupPending=id(before)!=null;
                try{
                    DocumentSnapshot published=await(latest.get(Source.SERVER));
                    if(payload.backupId.equals(id(published))&&STATUS_COMPLETE.equals(published.getString("status"))
                            &&payload.checksumSha256.equals(published.getString("checksum_sha256"))){
                        cleanupPrevious(latest,before,uid,payload.backupId);
                        pruneAbandoned(latest,uid,payload.backupId);
                        cleanupPending=false;
                    }
                }catch(Exception ignored){cleanupPending=true;}
                final boolean pendingCleanup=cleanupPending;
                MAIN.post(()->callback.onSuccess(new UploadResult(payload.backupId,uploadedAt,
                        payload.chunkDocuments.size(),payload.compressedBytes,payload.encryptedBytes,
                        payload.checksumSha256,payload.clientSideEncrypted,pendingCleanup)));
            }catch(Exception failure){
                if(generation!=null){
                    try{
                        requireAccount(uid);
                        // The manifest write could have succeeded despite a timeout. Never delete the active generation.
                        DocumentSnapshot current=await(latest.get(Source.SERVER));
                        if(!payload.backupId.equals(id(current)))
                            deleteGeneration(generation,(long)payload.chunkDocuments.size(),uid);
                    }catch(Exception ignored){}
                }
                MAIN.post(()->callback.onError(failure));
            }
        });
    }

    private void verifyStagedGeneration(DocumentReference generation,String uid,PreparedUpload payload)throws Exception{
        int count=payload.chunkDocuments.size();
        for(int offset=0;offset<count;offset+=CloudBackupLimits.CHUNKS_PER_BATCH){
            requireAccount(uid);
            int end=CloudBackupLimits.endOfBatch(offset,count);
            QuerySnapshot result=await(generation.collection(COLLECTION_CHUNKS).orderBy("chunk_index")
                    .startAt(offset).endBefore(end).get(Source.SERVER));
            if(result.size()!=end-offset)throw new IllegalStateException("Staged cloud backup is incomplete");
            for(DocumentSnapshot chunk:result.getDocuments()){
                Long index=chunk.getLong("chunk_index");
                if(index==null||index<offset||index>=end)throw new IllegalStateException("Invalid staged chunk index");
                Map<String,Object> expected=payload.chunkDocuments.get(index.intValue());
                if(!chunk.getId().equals(createChunkDocumentId(index.intValue()))
                        ||!uid.equals(chunk.getString("owner_uid"))||!payload.backupId.equals(chunk.getString("backup_id"))
                        ||!Objects.equals(expected.get("payload"),chunk.getString("payload"))
                        ||!Objects.equals(Long.valueOf(count),chunk.getLong("chunk_count")))
                    throw new IllegalStateException("Staged cloud backup checksum/content mismatch");
            }
        }
    }

    private void cleanupPrevious(DocumentReference latest,DocumentSnapshot previous,String uid,String published)throws Exception{
        String old=id(previous);
        if(old==null||old.equals(published))return;
        if(CloudBackupLimits.usesGeneration(previous.getString("chunk_storage"))){
            if(CloudBackupLimits.safeGenerationId(old))
                deleteGeneration(latest.collection(GENERATIONS).document(old),previous.getLong("chunk_count"),uid);
            return;
        }
        // Legacy chunks can share document IDs on older clients; recheck identity in a transaction.
        QuerySnapshot legacy=await(latest.collection(COLLECTION_CHUNKS).whereEqualTo("backup_id",old).get(Source.SERVER));
        List<DocumentSnapshot> docs=legacy.getDocuments();
        for(int offset=0;offset<docs.size();offset+=CloudBackupLimits.CHUNKS_PER_BATCH){
            final int start=offset,end=CloudBackupLimits.endOfBatch(offset,docs.size());
            await(firestore.runTransaction(transaction->{
                requireAccount(uid);
                DocumentSnapshot active=transaction.get(latest);
                if(!CloudBackupLimits.usesGeneration(active.getString("chunk_storage"))||old.equals(id(active)))return null;
                List<DocumentReference> retired=new ArrayList<>();
                for(int i=start;i<end;i++){
                    DocumentSnapshot snap=transaction.get(docs.get(i).getReference());
                    if(snap.exists()&&old.equals(snap.getString("backup_id"))&&uid.equals(snap.getString("owner_uid")))retired.add(snap.getReference());
                }
                for(DocumentReference ref:retired)transaction.delete(ref);
                return null;
            }));
        }
    }

    private void pruneAbandoned(DocumentReference latest,String uid,String published)throws Exception{
        long cutoff=System.currentTimeMillis()-ABANDONED_AGE_MS;
        QuerySnapshot generations=await(latest.collection(GENERATIONS).get(Source.SERVER));
        for(DocumentSnapshot stage:generations.getDocuments()){
            com.google.firebase.Timestamp timestamp=stage.getTimestamp("created_at");
            if(stage.getId().equals(published))continue;
            if(!Boolean.TRUE.equals(stage.getBoolean("superseded"))&&(timestamp==null||timestamp.toDate().getTime()>cutoff))continue;
            // Re-read pointer before deletion so a competing publication cannot be pruned.
            DocumentSnapshot current=await(latest.get(Source.SERVER));
            if(stage.getId().equals(id(current)))continue;
            deleteGeneration(stage.getReference(),stage.getLong("chunk_count"),uid);
        }
        // Old-layout backups remain readable until the first successful v2 backup.
        // Keep their chunks for one day, then remove only legacy documents with sufficiently old timestamps.
        DocumentSnapshot current=await(latest.get(Source.SERVER));
        if(!CloudBackupLimits.GENERATION_STORAGE.equals(current.getString("chunk_storage")))return;
        QuerySnapshot legacy=await(latest.collection(COLLECTION_CHUNKS).get(Source.SERVER));
        List<DocumentSnapshot> stale=new ArrayList<>();
        for(DocumentSnapshot chunk:legacy.getDocuments()){
            Long created=chunk.getLong("backup_created_at");
            if(created!=null&&created<cutoff)stale.add(chunk);
        }
        deleteChunkDocuments(stale,uid);
    }

    @NonNull
    private PreparedUpload createLegacyPreparedUpload(
            @NonNull FirebaseUser firebaseUser,
            @NonNull CloudBackupPayloadBuilder
                    .CloudBackupPayload payload
    ) {
        validateBackupIdentity(
                payload.getBackupId(),
                payload.getCreatedAt()
        );

        validateChunks(
                payload.getChunks(),
                payload.getEncodedCharacters()
        );

        List<Map<String, Object>> chunkDocuments =
                new ArrayList<>();

        for (int chunkIndex = 0;
             chunkIndex
                     < payload.getChunks().size();
             chunkIndex++) {

            String chunkContent =
                    payload.getChunks()
                            .get(chunkIndex);

            chunkDocuments.add(
                    createLegacyChunkDocument(
                            firebaseUser,
                            payload,
                            chunkIndex,
                            chunkContent
                    )
            );
        }

        Map<String, Object> metadata =
                createLegacyMetadataDocument(
                        firebaseUser,
                        payload
                );

        return new PreparedUpload(
                payload.getBackupId(),
                false,
                payload.getCompressedBytes(),
                0,
                payload.getChecksumSha256(),
                chunkDocuments,
                metadata
        );
    }

    @NonNull
    private PreparedUpload createEncryptedPreparedUpload(
            @NonNull FirebaseUser firebaseUser,
            @NonNull EncryptedCloudBackupPayloadBuilder
                    .EncryptedCloudBackupPayload payload
    ) {
        validateBackupIdentity(
                payload.getBackupId(),
                payload.getCreatedAt()
        );

        validateChunks(
                payload.getChunks(),
                payload.getEncodedCharacters()
        );

        if (payload.getEncryptedBytes() <= 0) {
            throw new IllegalArgumentException(
                    "Encrypted cloud backup size "
                            + "is invalid."
            );
        }

        if (payload.getCompressedPlaintextBytes()
                <= 0) {

            throw new IllegalArgumentException(
                    "Compressed plaintext size "
                            + "is invalid."
            );
        }

        validateSha256Checksum(
                payload.getPlaintextChecksumSha256(),
                "plaintext checksum"
        );

        validateSha256Checksum(
                payload.getEncryptedChecksumSha256(),
                "encrypted checksum"
        );

        List<Map<String, Object>> chunkDocuments =
                new ArrayList<>();

        for (int chunkIndex = 0;
             chunkIndex
                     < payload.getChunks().size();
             chunkIndex++) {

            String chunkContent =
                    payload.getChunks()
                            .get(chunkIndex);

            chunkDocuments.add(
                    createEncryptedChunkDocument(
                            firebaseUser,
                            payload,
                            chunkIndex,
                            chunkContent
                    )
            );
        }

        Map<String, Object> metadata =
                createEncryptedMetadataDocument(
                        firebaseUser,
                        payload
                );

        return new PreparedUpload(
                payload.getBackupId(),
                true,
                payload.getCompressedPlaintextBytes(),
                payload.getEncryptedBytes(),
                payload.getEncryptedChecksumSha256(),
                chunkDocuments,
                metadata
        );
    }

    @NonNull
    private Map<String, Object> createLegacyChunkDocument(
            @NonNull FirebaseUser firebaseUser,
            @NonNull CloudBackupPayloadBuilder
                    .CloudBackupPayload payload,
            int chunkIndex,
            @NonNull String chunkContent
    ) {
        Map<String, Object> chunkData =
                new HashMap<>();

        chunkData.put(
                "owner_uid",
                firebaseUser.getUid()
        );

        chunkData.put(
                "backup_id",
                payload.getBackupId()
        );

        chunkData.put(
                "chunk_index",
                chunkIndex
        );

        chunkData.put(
                "chunk_count",
                payload.getChunkCount()
        );

        chunkData.put(
                "payload",
                chunkContent
        );

        chunkData.put(
                "payload_format",
                LEGACY_PAYLOAD_FORMAT
        );

        chunkData.put(
                "payload_format_version",
                LEGACY_PAYLOAD_FORMAT_VERSION
        );

        chunkData.put(
                "is_client_side_encrypted",
                false
        );

        chunkData.put(
                "encoding",
                payload.getEncodingType()
        );

        chunkData.put(
                "compression",
                payload.getCompressionType()
        );

        chunkData.put(
                "checksum_sha256",
                payload.getChecksumSha256()
        );

        chunkData.put(
                "backup_created_at",
                payload.getCreatedAt()
        );

        return chunkData;
    }

    @NonNull
    private Map<String, Object> createEncryptedChunkDocument(
            @NonNull FirebaseUser firebaseUser,
            @NonNull EncryptedCloudBackupPayloadBuilder
                    .EncryptedCloudBackupPayload payload,
            int chunkIndex,
            @NonNull String chunkContent
    ) {
        Map<String, Object> chunkData =
                new HashMap<>();

        chunkData.put(
                "owner_uid",
                firebaseUser.getUid()
        );

        chunkData.put(
                "backup_id",
                payload.getBackupId()
        );

        chunkData.put(
                "chunk_index",
                chunkIndex
        );

        chunkData.put(
                "chunk_count",
                payload.getChunkCount()
        );

        chunkData.put(
                "payload",
                chunkContent
        );

        chunkData.put(
                "payload_format",
                payload.getEncryptedPayloadFormat()
        );

        chunkData.put(
                "payload_format_version",
                payload.getEncryptedPayloadFormatVersion()
        );

        chunkData.put(
                "is_client_side_encrypted",
                true
        );

        chunkData.put(
                "encoding",
                payload.getOuterEncoding()
        );

        chunkData.put(
                "compression",
                payload.getInnerCompression()
        );

        chunkData.put(
                "encryption_version",
                payload.getEncryptionVersion()
        );

        chunkData.put(
                "encrypted_checksum_sha256",
                payload.getEncryptedChecksumSha256()
        );

        /*
         * checksum_sha256 remains available as a common
         * integrity field. For encrypted backups it
         * represents the ciphertext checksum.
         */
        chunkData.put(
                "checksum_sha256",
                payload.getEncryptedChecksumSha256()
        );

        chunkData.put(
                "backup_created_at",
                payload.getCreatedAt()
        );

        return chunkData;
    }

    @NonNull
    private Map<String, Object> createLegacyMetadataDocument(
            @NonNull FirebaseUser firebaseUser,
            @NonNull CloudBackupPayloadBuilder
                    .CloudBackupPayload payload
    ) {
        CloudBackupPayloadBuilder.BackupOverview overview =
                payload.getOverview();

        Map<String, Object> metadata =
                createCommonMetadata(
                        firebaseUser,
                        payload.getBackupId(),
                        payload.getCreatedAt(),
                        payload.getBackupFormat(),
                        payload.getBackupFormatVersion(),
                        payload.getDatabaseSchemaVersion(),
                        payload.getChunkCount(),
                        payload.getRawJsonBytes(),
                        payload.getCompressedBytes(),
                        payload.getEncodedCharacters(),
                        overview
                );

        metadata.put(
                "payload_format",
                LEGACY_PAYLOAD_FORMAT
        );

        metadata.put(
                "payload_format_version",
                LEGACY_PAYLOAD_FORMAT_VERSION
        );

        metadata.put(
                "is_client_side_encrypted",
                false
        );

        metadata.put(
                "compression",
                payload.getCompressionType()
        );

        metadata.put(
                "encoding",
                payload.getEncodingType()
        );

        metadata.put(
                "checksum_sha256",
                payload.getChecksumSha256()
        );

        metadata.put(
                "plaintext_checksum_sha256",
                payload.getChecksumSha256()
        );

        metadata.put(
                "encrypted_bytes",
                0
        );

        return metadata;
    }

    @NonNull
    private Map<String, Object> createEncryptedMetadataDocument(
            @NonNull FirebaseUser firebaseUser,
            @NonNull EncryptedCloudBackupPayloadBuilder
                    .EncryptedCloudBackupPayload payload
    ) {
        CloudBackupPayloadBuilder.BackupOverview overview =
                payload.getOverview();

        Map<String, Object> metadata =
                createCommonMetadata(
                        firebaseUser,
                        payload.getBackupId(),
                        payload.getCreatedAt(),
                        payload.getBackupFormat(),
                        payload.getBackupFormatVersion(),
                        payload.getDatabaseSchemaVersion(),
                        payload.getChunkCount(),
                        payload.getRawJsonBytes(),
                        payload.getCompressedPlaintextBytes(),
                        payload.getEncodedCharacters(),
                        overview
                );

        metadata.put(
                "payload_format",
                payload.getEncryptedPayloadFormat()
        );

        metadata.put(
                "payload_format_version",
                payload.getEncryptedPayloadFormatVersion()
        );

        metadata.put(
                "is_client_side_encrypted",
                true
        );

        metadata.put(
                "compression",
                payload.getInnerCompression()
        );

        metadata.put(
                "encoding",
                payload.getOuterEncoding()
        );

        metadata.put(
                "associated_data_scheme",
                payload.getAssociatedDataScheme()
        );

        metadata.put(
                "encryption_version",
                payload.getEncryptionVersion()
        );

        metadata.put(
                "cipher_transformation",
                payload.getCipherTransformation()
        );

        metadata.put(
                "kdf_algorithm",
                payload.getKdfAlgorithm()
        );

        metadata.put(
                "kdf_iterations",
                payload.getKdfIterations()
        );

        metadata.put(
                "key_length_bits",
                payload.getKeyLengthBits()
        );

        metadata.put(
                "gcm_tag_length_bits",
                payload.getGcmTagLengthBits()
        );

        metadata.put(
                "salt_base64",
                payload.getSaltBase64()
        );

        metadata.put(
                "initialization_vector_base64",
                payload.getInitializationVectorBase64()
        );

        metadata.put(
                "plaintext_checksum_sha256",
                payload.getPlaintextChecksumSha256()
        );

        metadata.put(
                "encrypted_checksum_sha256",
                payload.getEncryptedChecksumSha256()
        );

        metadata.put(
                "checksum_sha256",
                payload.getEncryptedChecksumSha256()
        );

        metadata.put(
                "compressed_plaintext_bytes",
                payload.getCompressedPlaintextBytes()
        );

        metadata.put(
                "encrypted_bytes",
                payload.getEncryptedBytes()
        );

        return metadata;
    }

    @NonNull
    private Map<String, Object> createCommonMetadata(
            @NonNull FirebaseUser firebaseUser,
            @NonNull String backupId,
            long backupCreatedAt,
            @NonNull String backupFormat,
            int backupFormatVersion,
            int databaseSchemaVersion,
            int chunkCount,
            int rawJsonBytes,
            int compressedBytes,
            int encodedCharacters,
            @NonNull CloudBackupPayloadBuilder
                    .BackupOverview overview
    ) {
        Map<String, Object> metadata =
                new HashMap<>();

        metadata.put(
                "owner_uid",
                firebaseUser.getUid()
        );

        metadata.put(
                "backup_id",
                backupId
        );

        metadata.put(
                "status",
                STATUS_COMPLETE
        );

        metadata.put(
                "backup_format",
                backupFormat
        );

        metadata.put(
                "backup_format_version",
                backupFormatVersion
        );

        metadata.put(
                "database_schema_version",
                databaseSchemaVersion
        );

        metadata.put(
                "backup_created_at",
                backupCreatedAt
        );

        metadata.put(
                "chunk_count",
                chunkCount
        );

        metadata.put(
                "raw_json_bytes",
                rawJsonBytes
        );

        metadata.put(
                "compressed_bytes",
                compressedBytes
        );

        metadata.put(
                "encoded_characters",
                encodedCharacters
        );

        metadata.put(
                "profile_count",
                overview.getProfileCount()
        );

        metadata.put(
                "lesson_progress_count",
                overview.getLessonProgressCount()
        );

        metadata.put(
                "quiz_attempt_count",
                overview.getQuizAttemptCount()
        );

        metadata.put(
                "doubt_count",
                overview.getDoubtCount()
        );

        metadata.put(
                "preference_item_count",
                overview.getPreferenceItemCount()
        );

        metadata.put(
                "total_database_rows",
                overview.getTotalDatabaseRows()
        );

        metadata.put(
                "app_package",
                APP_PACKAGE
        );

        return metadata;
    }

    private void validateChunks(
            @NonNull List<String> chunks,
            int expectedEncodedCharacters
    ) {
        if (chunks.isEmpty()) {
            throw new IllegalArgumentException(
                    "Cloud backup contains no chunks."
            );
        }

        if (chunks.size()
                > CloudBackupPayloadBuilder
                .MAX_CHUNK_COUNT) {

            throw new IllegalArgumentException(
                    "Cloud backup chunk count exceeds "
                            + "the supported limit."
            );
        }

        long actualCharacterCount = 0L;

        for (String chunk : chunks) {
            if (chunk == null
                    || chunk.isEmpty()) {

                throw new IllegalArgumentException(
                        "Cloud backup contains an "
                                + "empty chunk."
                );
            }

            if (chunk.length()
                    > CloudBackupPayloadBuilder
                    .CHUNK_CHARACTER_LIMIT) {

                throw new IllegalArgumentException(
                        "Cloud backup chunk exceeds "
                                + "the supported size."
                );
            }

            actualCharacterCount +=
                    chunk.length();

            if (actualCharacterCount
                    > Integer.MAX_VALUE) {

                throw new IllegalArgumentException(
                        "Cloud backup encoded payload "
                                + "is too large."
                );
            }
        }

        if (actualCharacterCount
                != expectedEncodedCharacters) {

            throw new IllegalArgumentException(
                    "Cloud backup encoded size does "
                            + "not match its metadata."
            );
        }
    }

    private void validateBackupIdentity(
            @NonNull String backupId,
            long createdAt
    ) {
        if (backupId.trim().isEmpty()) {
            throw new IllegalArgumentException(
                    "Cloud backup ID is unavailable."
            );
        }

        if (createdAt <= 0L) {
            throw new IllegalArgumentException(
                    "Cloud backup creation time "
                            + "is invalid."
            );
        }
    }

    private void validateSha256Checksum(
            @NonNull String checksum,
            @NonNull String fieldDescription
    ) {
        if (!checksum.matches(
                "[0-9a-fA-F]{64}"
        )) {
            throw new IllegalArgumentException(
                    "Cloud backup "
                            + fieldDescription
                            + " is invalid."
            );
        }
    }

    private Exception validateVerifiedUser(
            @NonNull FirebaseUser firebaseUser
    ) {
        if (!firebaseUser.isEmailVerified()) {
            return new IllegalStateException(
                    "Cloud backup requires a "
                            + "verified email account."
            );
        }

        if (firebaseUser.getUid()
                .trim()
                .isEmpty()) {

            return new IllegalStateException(
                    "Firebase user ID is unavailable."
            );
        }

        return null;
    }

    @NonNull
    private DocumentReference getLatestBackupReference(
            @NonNull String userId
    ) {
        return firestore
                .collection(
                        COLLECTION_USERS
                )
                .document(
                        userId
                )
                .collection(
                        COLLECTION_CLOUD_BACKUPS
                )
                .document(
                        LATEST_BACKUP_DOCUMENT
                );
    }

    @NonNull
    private String createChunkDocumentId(
            int chunkIndex
    ) {
        return String.format(
                Locale.US,
                "chunk_%03d",
                chunkIndex
        );
    }

    @NonNull
    private CloudBackupMetadata createMetadata(
            @NonNull DocumentSnapshot documentSnapshot
    ) {
        boolean clientSideEncrypted =
                getBooleanValue(
                        documentSnapshot,
                        "is_client_side_encrypted"
                );

        String commonChecksum =
                getStringValue(
                        documentSnapshot,
                        "checksum_sha256"
                );

        String plaintextChecksum =
                getStringValue(
                        documentSnapshot,
                        "plaintext_checksum_sha256"
                );

        String encryptedChecksum =
                getStringValue(
                        documentSnapshot,
                        "encrypted_checksum_sha256"
                );

        if (plaintextChecksum.isEmpty()
                && !clientSideEncrypted) {

            plaintextChecksum =
                    commonChecksum;
        }

        if (encryptedChecksum.isEmpty()
                && clientSideEncrypted) {

            encryptedChecksum =
                    commonChecksum;
        }

        String effectiveChecksum =
                clientSideEncrypted
                        ? encryptedChecksum
                        : plaintextChecksum;

        if (effectiveChecksum.isEmpty()) {
            effectiveChecksum =
                    commonChecksum;
        }

        return new CloudBackupMetadata(
                getStringValue(
                        documentSnapshot,
                        "backup_id"
                ),
                getStringValue(
                        documentSnapshot,
                        "status"
                ),
                effectiveChecksum,
                plaintextChecksum,
                encryptedChecksum,
                getStringValue(
                        documentSnapshot,
                        "payload_format"
                ),
                getIntValue(
                        documentSnapshot,
                        "payload_format_version"
                ),
                clientSideEncrypted,
                getLongValue(
                        documentSnapshot,
                        "backup_created_at"
                ),
                getLongValue(
                        documentSnapshot,
                        "uploaded_at_client"
                ),
                getIntValue(
                        documentSnapshot,
                        "chunk_count"
                ),
                getIntValue(
                        documentSnapshot,
                        "compressed_bytes"
                ),
                getIntValue(
                        documentSnapshot,
                        "encrypted_bytes"
                ),
                getIntValue(
                        documentSnapshot,
                        "profile_count"
                ),
                getIntValue(
                        documentSnapshot,
                        "lesson_progress_count"
                ),
                getIntValue(
                        documentSnapshot,
                        "quiz_attempt_count"
                ),
                getIntValue(
                        documentSnapshot,
                        "doubt_count"
                ),
                getIntValue(
                        documentSnapshot,
                        "preference_item_count"
                ),
                getStringValue(
                        documentSnapshot,
                        "compression"
                ),
                getStringValue(
                        documentSnapshot,
                        "encoding"
                ),
                getStringValue(
                        documentSnapshot,
                        "associated_data_scheme"
                ),
                getIntValue(
                        documentSnapshot,
                        "encryption_version"
                ),
                getStringValue(
                        documentSnapshot,
                        "cipher_transformation"
                ),
                getStringValue(
                        documentSnapshot,
                        "kdf_algorithm"
                ),
                getIntValue(
                        documentSnapshot,
                        "kdf_iterations"
                ),
                getIntValue(
                        documentSnapshot,
                        "key_length_bits"
                ),
                getIntValue(
                        documentSnapshot,
                        "gcm_tag_length_bits"
                ),
                getStringValue(
                        documentSnapshot,
                        "salt_base64"
                ),
                getStringValue(
                        documentSnapshot,
                        "initialization_vector_base64"
                )
        );
    }

    public interface DeleteCallback {
        void onSuccess();

        void onError(@NonNull Exception exception);
    }

    @NonNull
    private String getStringValue(
            @NonNull DocumentSnapshot snapshot,
            @NonNull String fieldName
    ) {
        String value =
                snapshot.getString(
                        fieldName
                );

        return value == null
                ? ""
                : value;
    }

    private long getLongValue(
            @NonNull DocumentSnapshot snapshot,
            @NonNull String fieldName
    ) {
        Long value =
                snapshot.getLong(
                        fieldName
                );

        return value == null
                ? 0L
                : value;
    }

    private int getIntValue(
            @NonNull DocumentSnapshot snapshot,
            @NonNull String fieldName
    ) {
        Long value =
                snapshot.getLong(
                        fieldName
                );

        if (value == null) {
            return 0;
        }

        if (value > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }

        if (value < Integer.MIN_VALUE) {
            return Integer.MIN_VALUE;
        }

        return value.intValue();
    }

    private boolean getBooleanValue(
            @NonNull DocumentSnapshot snapshot,
            @NonNull String fieldName
    ) {
        Boolean value =
                snapshot.getBoolean(
                        fieldName
                );

        return value != null
                && value;
    }

    public interface UploadCallback {

        void onSuccess(
                @NonNull UploadResult uploadResult
        );

        void onError(
                @NonNull Exception exception
        );
    }

    public interface MetadataCallback {

        void onLoaded(
                CloudBackupMetadata cloudBackupMetadata
        );

        void onError(
                @NonNull Exception exception
        );
    }

    public static final class UploadResult {

        private final String backupId;

        private final long uploadedAt;

        private final int chunkCount;

        private final int compressedBytes;

        private final int encryptedBytes;

        private final String checksumSha256;

        private final boolean clientSideEncrypted;
        private final boolean cleanupPending;

        private UploadResult(
                @NonNull String backupId,
                long uploadedAt,
                int chunkCount,
                int compressedBytes,
                int encryptedBytes,
                @NonNull String checksumSha256,
                boolean clientSideEncrypted,boolean cleanupPending
        ) {
            this.backupId =
                    backupId;

            this.uploadedAt =
                    uploadedAt;

            this.chunkCount =
                    chunkCount;

            this.compressedBytes =
                    compressedBytes;

            this.encryptedBytes =
                    encryptedBytes;

            this.checksumSha256 =
                    checksumSha256;

            this.clientSideEncrypted =
                    clientSideEncrypted;
            this.cleanupPending=cleanupPending;
        }

        @NonNull
        public String getBackupId() {
            return backupId;
        }

        public long getUploadedAt() {
            return uploadedAt;
        }

        public int getChunkCount() {
            return chunkCount;
        }

        public int getCompressedBytes() {
            return compressedBytes;
        }

        public int getEncryptedBytes() {
            return encryptedBytes;
        }

        @NonNull
        public String getChecksumSha256() {
            return checksumSha256;
        }

        public boolean isClientSideEncrypted() {
            return clientSideEncrypted;
        }

        public boolean isCleanupPending(){return cleanupPending;}

        public int getStoredPayloadBytes() {
            return clientSideEncrypted
                    && encryptedBytes > 0
                    ? encryptedBytes
                    : compressedBytes;
        }
    }

    public static final class CloudBackupMetadata {

        private final String backupId;

        private final String status;

        private final String checksumSha256;

        private final String plaintextChecksumSha256;

        private final String encryptedChecksumSha256;

        private final String payloadFormat;

        private final int payloadFormatVersion;

        private final boolean clientSideEncrypted;

        private final long backupCreatedAt;

        private final long uploadedAt;

        private final int chunkCount;

        private final int compressedBytes;

        private final int encryptedBytes;

        private final int profileCount;

        private final int lessonProgressCount;

        private final int quizAttemptCount;

        private final int doubtCount;

        private final int preferenceItemCount;

        private final String compression;

        private final String encoding;

        private final String associatedDataScheme;

        private final int encryptionVersion;

        private final String cipherTransformation;

        private final String kdfAlgorithm;

        private final int kdfIterations;

        private final int keyLengthBits;

        private final int gcmTagLengthBits;

        private final String saltBase64;

        private final String initializationVectorBase64;

        private CloudBackupMetadata(
                @NonNull String backupId,
                @NonNull String status,
                @NonNull String checksumSha256,
                @NonNull String plaintextChecksumSha256,
                @NonNull String encryptedChecksumSha256,
                @NonNull String payloadFormat,
                int payloadFormatVersion,
                boolean clientSideEncrypted,
                long backupCreatedAt,
                long uploadedAt,
                int chunkCount,
                int compressedBytes,
                int encryptedBytes,
                int profileCount,
                int lessonProgressCount,
                int quizAttemptCount,
                int doubtCount,
                int preferenceItemCount,
                @NonNull String compression,
                @NonNull String encoding,
                @NonNull String associatedDataScheme,
                int encryptionVersion,
                @NonNull String cipherTransformation,
                @NonNull String kdfAlgorithm,
                int kdfIterations,
                int keyLengthBits,
                int gcmTagLengthBits,
                @NonNull String saltBase64,
                @NonNull String initializationVectorBase64
        ) {
            this.backupId =
                    backupId;

            this.status =
                    status;

            this.checksumSha256 =
                    checksumSha256;

            this.plaintextChecksumSha256 =
                    plaintextChecksumSha256;

            this.encryptedChecksumSha256 =
                    encryptedChecksumSha256;

            this.payloadFormat =
                    payloadFormat;

            this.payloadFormatVersion =
                    payloadFormatVersion;

            this.clientSideEncrypted =
                    clientSideEncrypted;

            this.backupCreatedAt =
                    backupCreatedAt;

            this.uploadedAt =
                    uploadedAt;

            this.chunkCount =
                    chunkCount;

            this.compressedBytes =
                    compressedBytes;

            this.encryptedBytes =
                    encryptedBytes;

            this.profileCount =
                    profileCount;

            this.lessonProgressCount =
                    lessonProgressCount;

            this.quizAttemptCount =
                    quizAttemptCount;

            this.doubtCount =
                    doubtCount;

            this.preferenceItemCount =
                    preferenceItemCount;

            this.compression =
                    compression;

            this.encoding =
                    encoding;

            this.associatedDataScheme =
                    associatedDataScheme;

            this.encryptionVersion =
                    encryptionVersion;

            this.cipherTransformation =
                    cipherTransformation;

            this.kdfAlgorithm =
                    kdfAlgorithm;

            this.kdfIterations =
                    kdfIterations;

            this.keyLengthBits =
                    keyLengthBits;

            this.gcmTagLengthBits =
                    gcmTagLengthBits;

            this.saltBase64 =
                    saltBase64;

            this.initializationVectorBase64 =
                    initializationVectorBase64;
        }

        @NonNull
        public String getBackupId() {
            return backupId;
        }

        @NonNull
        public String getStatus() {
            return status;
        }

        @NonNull
        public String getChecksumSha256() {
            return checksumSha256;
        }

        @NonNull
        public String getPlaintextChecksumSha256() {
            return plaintextChecksumSha256;
        }

        @NonNull
        public String getEncryptedChecksumSha256() {
            return encryptedChecksumSha256;
        }

        @NonNull
        public String getPayloadFormat() {
            return payloadFormat;
        }

        public int getPayloadFormatVersion() {
            return payloadFormatVersion;
        }

        public boolean isClientSideEncrypted() {
            return clientSideEncrypted;
        }

        public long getBackupCreatedAt() {
            return backupCreatedAt;
        }

        public long getUploadedAt() {
            return uploadedAt;
        }

        public int getChunkCount() {
            return chunkCount;
        }

        public int getCompressedBytes() {
            return compressedBytes;
        }

        public int getEncryptedBytes() {
            return encryptedBytes;
        }

        public int getStoredPayloadBytes() {
            return clientSideEncrypted
                    && encryptedBytes > 0
                    ? encryptedBytes
                    : compressedBytes;
        }

        public int getProfileCount() {
            return profileCount;
        }

        public int getLessonProgressCount() {
            return lessonProgressCount;
        }

        public int getQuizAttemptCount() {
            return quizAttemptCount;
        }

        public int getDoubtCount() {
            return doubtCount;
        }

        public int getPreferenceItemCount() {
            return preferenceItemCount;
        }

        @NonNull
        public String getCompression() {
            return compression;
        }

        @NonNull
        public String getEncoding() {
            return encoding;
        }

        @NonNull
        public String getAssociatedDataScheme() {
            return associatedDataScheme;
        }

        public int getEncryptionVersion() {
            return encryptionVersion;
        }

        @NonNull
        public String getCipherTransformation() {
            return cipherTransformation;
        }

        @NonNull
        public String getKdfAlgorithm() {
            return kdfAlgorithm;
        }

        public int getKdfIterations() {
            return kdfIterations;
        }

        public int getKeyLengthBits() {
            return keyLengthBits;
        }

        public int getGcmTagLengthBits() {
            return gcmTagLengthBits;
        }

        @NonNull
        public String getSaltBase64() {
            return saltBase64;
        }

        @NonNull
        public String getInitializationVectorBase64() {
            return initializationVectorBase64;
        }

        public boolean isComplete() {
            return STATUS_COMPLETE.equals(
                    status
            );
        }
    }

    private static final class PreparedUpload {

        private final String backupId;

        private final boolean clientSideEncrypted;

        private final int compressedBytes;

        private final int encryptedBytes;

        private final String checksumSha256;

        private final List<Map<String, Object>>
                chunkDocuments;

        private final Map<String, Object> metadata;

        private PreparedUpload(
                @NonNull String backupId,
                boolean clientSideEncrypted,
                int compressedBytes,
                int encryptedBytes,
                @NonNull String checksumSha256,
                @NonNull List<Map<String, Object>>
                        chunkDocuments,
                @NonNull Map<String, Object> metadata
        ) {
            this.backupId =
                    backupId;

            this.clientSideEncrypted =
                    clientSideEncrypted;

            this.compressedBytes =
                    compressedBytes;

            this.encryptedBytes =
                    encryptedBytes;

            this.checksumSha256 =
                    checksumSha256;

            this.chunkDocuments =
                    Collections.unmodifiableList(
                            new ArrayList<>(
                                    chunkDocuments
                            )
                    );

            this.metadata =
                    Collections.unmodifiableMap(
                            new HashMap<>(
                                    metadata
                            )
                    );
        }
    }
}

