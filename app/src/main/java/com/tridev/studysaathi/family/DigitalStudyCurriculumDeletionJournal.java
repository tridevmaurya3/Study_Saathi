package com.tridev.studysaathi.family;

import android.database.Cursor;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import java.util.List;

/**
 * Local-only evidence of explicitly deleted curriculum records. Written in the
 * same source transaction as the confirmed delete, before foreign-key cascades.
 * No payload, remote ID or original file is stored. Not a sync activation.
 */
public final class DigitalStudyCurriculumDeletionJournal {
    private static final String TABLE = "digital_study_curriculum_deletions_v1";
    static final String CURRICULUM = DigitalStudyCurriculumCapture.CURRICULUM;
    static final String SUBJECT = DigitalStudyCurriculumCapture.SUBJECT;
    static final String BOOK = DigitalStudyCurriculumCapture.BOOK;
    private DigitalStudyCurriculumDeletionJournal() {}

    public static void recordExplicit(SupportSQLiteDatabase db, String table, long rowId) {
        if (!DigitalStudyIntegrationSession.configured()) return;
        FirebaseUser host;
        try { host = FirebaseAuth.getInstance().getCurrentUser(); }
        catch (IllegalStateException unavailable) { return; }
        if (host != null) {
            record(db, host.getUid(), table, rowId);
            DigitalStudyContentDeletionJournal.record(db, host.getUid(), table, rowId);
        }
    }

    static void record(SupportSQLiteDatabase db, String host, String target, long rowId) {
        if (!db.inTransaction()) throw new IllegalStateException("Deletion evidence requires source transaction");
        if (rowId <= 0) return;
        if (!CURRICULUM.equals(target) && !SUBJECT.equals(target) && !BOOK.equals(target))
            throw new IllegalArgumentException("Unknown curriculum delete target");
        String key = DigitalStudyDeletionJournal.hostKey(host);
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE +
                " (host_key TEXT NOT NULL, profile_id INTEGER NOT NULL, profile_created INTEGER NOT NULL," +
                " table_name TEXT NOT NULL, row_id INTEGER NOT NULL, row_created INTEGER NOT NULL," +
                " parent_row INTEGER NOT NULL, parent_created INTEGER NOT NULL," +
                " PRIMARY KEY(host_key,profile_id,profile_created,table_name,row_id,row_created,parent_row,parent_created))");
        String insert = "INSERT OR IGNORE INTO " + TABLE +
                " (host_key,profile_id,profile_created,table_name,row_id,row_created,parent_row,parent_created) ";
        String tree = " FROM school_subjects t JOIN school_curriculum_profiles c ON c.profile_id=t.profile_id" +
                " JOIN student_profiles s ON s.profile_id=c.profile_id";
        String predicate = CURRICULUM.equals(target) ? "s.profile_id=?" :
                SUBJECT.equals(target) ? "t.subject_row_id=?" : "b.book_row_id=?";
        db.execSQL(insert + "SELECT ?,s.profile_id,s.created_at,'school_books',b.book_row_id,b.created_at,t.subject_row_id,t.created_at" +
                tree + " JOIN school_books b ON b.subject_row_id=t.subject_row_id" +
                " WHERE s.created_at>0 AND t.subject_row_id>0 AND t.created_at>0 AND b.book_row_id>0 AND b.created_at>0 AND " + predicate,
                new Object[]{key,rowId});
        if (!BOOK.equals(target)) {
            db.execSQL(insert + "SELECT ?,s.profile_id,s.created_at,'school_subjects',t.subject_row_id,t.created_at,0,0" +
                    tree + " WHERE s.created_at>0 AND t.subject_row_id>0 AND t.created_at>0 AND " + predicate,
                    new Object[]{key,rowId});
        }
        if (CURRICULUM.equals(target)) {
            db.execSQL(insert + "SELECT ?,s.profile_id,s.created_at,'school_curriculum_profiles',0,0,0,0" +
                    " FROM school_curriculum_profiles c JOIN student_profiles s ON s.profile_id=c.profile_id" +
                    " WHERE s.created_at>0 AND s.profile_id=?",new Object[]{key,rowId});
        }
    }

    interface Visitor {
        boolean visit(String table, String localKey, String parentTable, String parentKey);
    }

    // A restored exact identity must not be treated as deleted. A missing record,
    // in the absence of a transaction-bound marker, is never deletion evidence.
    private static final String PRESENT =
            "EXISTS (SELECT 1 FROM student_profiles s JOIN school_curriculum_profiles c ON c.profile_id=s.profile_id" +
            " WHERE s.profile_id=j.profile_id AND s.created_at=j.profile_created AND (" +
            " j.table_name='school_curriculum_profiles' OR EXISTS (SELECT 1 FROM school_subjects t" +
            " WHERE t.profile_id=s.profile_id AND ((j.table_name='school_subjects' AND t.subject_row_id=j.row_id AND t.created_at=j.row_created)" +
            " OR (j.table_name='school_books' AND t.subject_row_id=j.parent_row AND t.created_at=j.parent_created" +
            " AND EXISTS (SELECT 1 FROM school_books b WHERE b.subject_row_id=t.subject_row_id AND b.book_row_id=j.row_id AND b.created_at=j.row_created))))))";

    static boolean visitAbsent(SupportSQLiteDatabase db, String host, long profile, long created,
                               List<?> scopes, Visitor visitor) {
        if (profile <= 0 || created <= 0 || scopes == null || !scopes.contains("curriculum")) return false;
        try (Cursor c = db.query("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?", new Object[]{TABLE})) {
            if (!c.moveToFirst()) return false;
        }
        Object[] args = {DigitalStudyDeletionJournal.hostKey(host), profile, created};
        String filter = "j.host_key=? AND j.profile_id=? AND j.profile_created=?";
        // This candidate scanner must run on a background writer connection. Retiring
        // restored markers and checking absence use the same SQLite snapshot.
        db.beginTransactionNonExclusive();
        try {
            db.execSQL("DELETE FROM " + TABLE + " WHERE rowid IN (SELECT j.rowid FROM " + TABLE +
                    " j WHERE " + filter + " AND " + PRESENT + ")",args);
            boolean found = false;
            try (Cursor c = db.query("SELECT table_name,row_id,row_created,parent_row,parent_created FROM " + TABLE +
                    " j WHERE " + filter + " AND NOT " + PRESENT +
                    " ORDER BY CASE table_name WHEN 'school_books' THEN 0 WHEN 'school_subjects' THEN 1 ELSE 2 END,row_id",args)) {
                while (c.moveToNext()) {
                    found = true;
                    String table = c.getString(0);
                    String local = CURRICULUM.equals(table) ? "curriculum" : DigitalStudyCurriculumCapture.rowKey(c.getLong(1),c.getLong(2));
                    String parentTable = BOOK.equals(table) ? SUBJECT : SUBJECT.equals(table) ? CURRICULUM : "";
                    String parent = BOOK.equals(table) ? DigitalStudyCurriculumCapture.rowKey(c.getLong(3),c.getLong(4)) : SUBJECT.equals(table) ? "curriculum" : "";
                    if (!visitor.visit(table,local,parentTable,parent)) return false;
                }
            }
            db.setTransactionSuccessful();
            return found;
        } finally { db.endTransaction(); }
    }
}
