package com.tridev.studysaathi.family;

import android.database.Cursor;
import androidx.sqlite.db.SupportSQLiteDatabase;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Candidate curriculum projection. No scheduler, Firebase operation, or consent change.
 * Caller must establish fresh explicit curriculum opt-in and verify the exact server grant
 * before enabling this projection for delivery. Local keys are for identity mapping only.
 */
final class DigitalStudyCurriculumCapture {
    private DigitalStudyCurriculumCapture() {}
    static final String CURRICULUM = "school_curriculum_profiles";
    static final String SUBJECT = "school_subjects";
    static final String BOOK = "school_books";
    static final String CURRICULUM_SQL =
            "SELECT c.education_board,c.school_pattern,c.section,c.academic_session,c.study_medium " +
            "FROM school_curriculum_profiles c JOIN student_profiles s ON s.profile_id=c.profile_id " +
            "WHERE s.profile_id=? AND s.created_at=?";
    static final String SUBJECT_SQL =
            "SELECT t.subject_row_id,t.created_at,t.subject_id,t.subject_name_english,t.subject_name_hindi," +
            "t.subject_code,t.book_name,t.book_code,t.publisher_name " +
            "FROM school_subjects t JOIN school_curriculum_profiles c ON c.profile_id=t.profile_id " +
            "JOIN student_profiles s ON s.profile_id=c.profile_id " +
            "WHERE s.profile_id=? AND s.created_at=? ORDER BY t.subject_row_id";
    static final String BOOK_SQL =
            "SELECT t.subject_row_id,t.created_at AS subject_created_at,b.book_row_id,b.created_at," +
            "b.book_id,b.book_title,b.book_subtitle,b.author_name,b.publisher_name,b.edition_name," +
            "b.publication_year,b.academic_session,b.class_name,b.education_board,b.study_medium," +
            "b.isbn_10,b.isbn_13,b.book_code,b.detected_cover_text " +
            "FROM school_books b JOIN school_subjects t ON t.subject_row_id=b.subject_row_id " +
            "JOIN school_curriculum_profiles c ON c.profile_id=t.profile_id " +
            "JOIN student_profiles s ON s.profile_id=c.profile_id " +
            "WHERE s.profile_id=? AND s.created_at=? ORDER BY t.subject_row_id,b.book_row_id";

    interface Sink {
        /** Local identity keys must be mapped to opaque record IDs, never sent as metadata. */
        boolean put(String table, String key, String parentTable, String parentKey, Map<String,Object> fields);
    }

    static boolean capture(SupportSQLiteDatabase db, long profile, long created, List<?> scopes,
                           BooleanSupplier stopped, Sink sink) {
        if (profile <= 0 || created <= 0 || scopes == null || !scopes.contains("curriculum")
                || stopped.getAsBoolean()) return false;
        Object[] args = {profile, created};
        // All three queries share a consistent snapshot so a concurrent cascade cannot
        // generate an orphaned child. No changes are made to the source database.
        db.beginTransactionNonExclusive();
        try {
            try (Cursor row = db.query(CURRICULUM_SQL, args)) {
                if (stopped.getAsBoolean()) return false;
                if (!row.moveToFirst()) return false; // missing is not deletion evidence
                if (!sink.put(CURRICULUM, "curriculum", "", "", project(CURRICULUM, row, 0))) return false;
            }
            try (Cursor row = db.query(SUBJECT_SQL, args)) {
                while (row.moveToNext()) {
                    if (stopped.getAsBoolean()) return false;
                    String key = rowKey(row.getLong(0), row.getLong(1));
                    if (!sink.put(SUBJECT, key, CURRICULUM, "curriculum", project(SUBJECT, row, 2))) return false;
                }
            }
            try (Cursor row = db.query(BOOK_SQL, args)) {
                while (row.moveToNext()) {
                    if (stopped.getAsBoolean()) return false;
                    String parent = rowKey(row.getLong(0), row.getLong(1));
                    String key = rowKey(row.getLong(2), row.getLong(3));
                    if (!sink.put(BOOK, key, SUBJECT, parent, project(BOOK, row, 4))) return false;
                }
            }
            if (stopped.getAsBoolean()) return false;
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    private static String rowKey(long id, long created) {
        // Zero timestamps exist in legacy imports; do not invent an identity for them.
        if (id <= 0 || created <= 0) throw new IllegalArgumentException("Unverified curriculum record identity");
        return id + ":" + created;
    }

    private static Map<String,Object> project(String table, Cursor row, int firstField) {
        Map<String,Object> fields = new LinkedHashMap<>();
        for (int i = firstField; i < row.getColumnCount(); i++) {
            if (!row.isNull(i) && row.getType(i) == Cursor.FIELD_TYPE_STRING)
                fields.put(row.getColumnName(i), row.getString(i));
        }
        return DigitalStudyExportPolicy.project(table, fields);
    }
}
