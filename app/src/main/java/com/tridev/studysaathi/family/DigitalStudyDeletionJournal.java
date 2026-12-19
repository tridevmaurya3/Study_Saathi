package com.tridev.studysaathi.family;

import android.database.Cursor;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

/**
 * Evidence of an explicit local profile deletion, not inferred from missing rows.
 * Written inside the SAME source transaction as the existing user-authorized delete;
 * rollback therefore rolls back the evidence too. Not part of the backup table allowlist.
 * This table contains only local identities, not profile payloads or scanned files.
 */
public final class DigitalStudyDeletionJournal {
    private static final String TABLE = "digital_study_explicit_deletions_v1";
    private DigitalStudyDeletionJournal() {}

    /** Existing user-initiated profile deletion is the only producer in this pilot. */
    public static void recordExplicitProfileDeletion(SupportSQLiteDatabase db, long profile) {
        if (!DigitalStudyIntegrationSession.configured()) return;
        FirebaseUser host;
        try { host = FirebaseAuth.getInstance().getCurrentUser(); }
        catch (IllegalStateException unavailable) { return; }
        if (host != null) record(db, host.getUid(), profile);
    }

    static String hostKey(String host) {
        if (host == null || host.isEmpty()) throw new IllegalArgumentException("Host account required");
        return DigitalStudyTextChunks.digest("digital-deletion-host-v1:" + host);
    }

    static void record(SupportSQLiteDatabase db, String host, long profile) {
        if (!db.inTransaction()) throw new IllegalStateException("Deletion evidence requires source transaction");
        if (profile <= 0) return;
        long created;
        try (Cursor c = db.query("SELECT created_at FROM student_profiles WHERE profile_id=?",
                new Object[]{profile})) {
            if (!c.moveToFirst() || (created = c.getLong(0)) <= 0) return;
        }
        String key = hostKey(host);
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE +
                " (host_key TEXT NOT NULL, profile_id INTEGER NOT NULL, created_at INTEGER NOT NULL," +
                " table_name TEXT NOT NULL, source_key TEXT NOT NULL," +
                " PRIMARY KEY(host_key,profile_id,created_at,table_name,source_key))");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE +
                " (host_key,profile_id,created_at,table_name,source_key) VALUES (?,?,?,'student_profiles','profile')",
                new Object[]{key,profile,created});
        db.execSQL("INSERT OR IGNORE INTO " + TABLE +
                " (host_key,profile_id,created_at,table_name,source_key)" +
                " SELECT ?,?,?,'lesson_progress',progress_key FROM lesson_progress" +
                " WHERE profile_id=? AND progress_key IS NOT NULL AND progress_key<>''",
                new Object[]{key,profile,created,profile});
    }

    static boolean exists(SupportSQLiteDatabase db) {
        try (Cursor c = db.query("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?",new Object[]{TABLE})) {
            return c.moveToFirst();
        }
    }

    interface Visitor { boolean visit(String table, String sourceKey); }

    /** Return false for missing proof or interrupted scans. No absence-only remote deletes. */
    static boolean visitAbsent(SupportSQLiteDatabase db, String host, long profile, long created, Visitor visitor) {
        if (!exists(db)) return false;
        try (Cursor c = db.query("SELECT table_name,source_key FROM " + TABLE +
                " WHERE host_key=? AND profile_id=? AND created_at=?" +
                " AND NOT EXISTS (SELECT 1 FROM student_profiles WHERE profile_id=? AND created_at=?)" +
                " ORDER BY table_name,source_key",
                new Object[]{hostKey(host),profile,created,profile,created})) {
            boolean evidence = false;
            while (c.moveToNext()) {
                evidence = true;
                if (!visitor.visit(c.getString(0),c.getString(1))) return false;
            }
            return evidence;
        }
    }

    /** When the exact profile is restored, retire old evidence, without touching study rows. */
    static void clearIfRestored(SupportSQLiteDatabase db, String host, long profile, long created) {
        if (!exists(db)) return;
        String key=hostKey(host);
        try (Cursor c=db.query("SELECT 1 FROM " + TABLE + " WHERE host_key=? AND profile_id=? AND created_at=? LIMIT 1",
                new Object[]{key,profile,created})) { if(!c.moveToFirst())return; }
        db.execSQL("DELETE FROM " + TABLE + " WHERE host_key=? AND profile_id=? AND created_at=?" +
                " AND EXISTS (SELECT 1 FROM student_profiles WHERE profile_id=? AND created_at=?)",
                new Object[]{key,profile,created,profile,created});
    }
}
