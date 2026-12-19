package com.tridev.studysaathi.family;

import android.content.Context;
import android.content.SharedPreferences;
import java.nio.charset.StandardCharsets;

/** Device-local mapping; never export raw local row IDs or reuse a different account's mapping.
 * Cross-device adoption requires an explicitly verified canonical mapping in a later phase.
 */
public final class DigitalStudyIdentityStore {
    private static final Object LOCK = new Object();
    private final SharedPreferences prefs;
    public DigitalStudyIdentityStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences("digital_study_identity_device_v1", Context.MODE_PRIVATE);
    }
    public String studentId(String ownerUid, long localProfileId, long profileCreatedAt) {
        if (ownerUid == null || ownerUid.isEmpty() || localProfileId <= 0 || profileCreatedAt <= 0)
            throw new IllegalArgumentException("Unverified local student identity");
        return getOrCreate("student", ownerUid, Long.toString(localProfileId), Long.toString(profileCreatedAt));
    }
    /** An extended candidate must match an existing student mapping, never create one on a scan. */
    String knownStudentId(String ownerUid,long localProfileId,long profileCreatedAt) {
        if(ownerUid==null||ownerUid.isEmpty()||localProfileId<=0||profileCreatedAt<=0)return null;
        synchronized(LOCK) {
            String id=prefs.getString(mappingKey("student",ownerUid,Long.toString(localProfileId),Long.toString(profileCreatedAt)),null);
            return DigitalStudyPairingRepository.validId(id)?id:null;
        }
    }
    public String recordId(String ownerUid, String studentId, String table, String stableSourceKey) {
        if (ownerUid == null || ownerUid.isEmpty() || !DigitalStudyPairingRepository.validId(studentId)
                || DigitalStudyExportPolicy.scopeFor(table).isEmpty() || stableSourceKey == null || stableSourceKey.isEmpty())
            throw new IllegalArgumentException("Invalid local record identity");
        return getOrCreate("record", ownerUid, studentId, table, stableSourceKey);
    }
    /** Deletion never manufactures a mapping for an unknown local record. */
    String knownRecordId(String ownerUid, String studentId, String table, String stableSourceKey) {
        if (ownerUid == null || ownerUid.isEmpty() || !DigitalStudyPairingRepository.validId(studentId)
                || DigitalStudyExportPolicy.scopeFor(table).isEmpty() || stableSourceKey == null || stableSourceKey.isEmpty())
            return null;
        synchronized (LOCK) {
            String id = prefs.getString(mappingKey("record",ownerUid,studentId,table,stableSourceKey),null);
            return DigitalStudyPairingRepository.validId(id) ? id : null;
        }
    }
    private static String mappingKey(String... parts) {
        StringBuilder key = new StringBuilder();
        for (String part : parts) key.append(part.length()).append(':').append(part);
        return DigitalStudyTextChunks.digest(key.toString());
    }
    private String getOrCreate(String... parts) {
        String digest = mappingKey(parts);
        synchronized (LOCK) {
            String id = prefs.getString(digest, null);
            if (DigitalStudyPairingRepository.validId(id)) return id;
            id = DigitalStudyPairingRepository.newOpaqueId();
            if (!prefs.edit().putString(digest, id).commit())
                throw new IllegalStateException("Unable to persist stable digital identity");
            return id;
        }
    }
}
