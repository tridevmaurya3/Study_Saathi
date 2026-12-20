package com.tridev.studysaathi.family;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Phase-one cross-app digital projection. Pure transformation, no Firebase writes.
 * Only call after the student's server-validated sharing grant has been established.
 * Never use this as an authorization check or replace the existing workspace sync.
 */
public final class DigitalStudyExportPolicy {
    private DigitalStudyExportPolicy() {}

    private static String fields(String table) {
        switch (table) {
            case "student_profiles": return "student_name education_board student_class study_medium explanation_language is_active";
            case "school_curriculum_profiles": return "education_board school_pattern section academic_session study_medium";
            case "school_subjects": return "subject_id subject_name_english subject_name_hindi subject_code book_name book_code publisher_name";
            case "school_books": return "book_id book_title book_subtitle author_name publisher_name edition_name publication_year academic_session class_name education_board study_medium isbn_10 isbn_13 book_code detected_cover_text";
            case "school_book_chapters": return "chapter_id chapter_number chapter_title_english chapter_title_hindi chapter_subtitle unit_name chapter_description learning_objectives important_topics";
            case "school_book_chapter_contents": return "content_id language_mode chapter_introduction_english chapter_introduction_hindi detailed_explanation_english detailed_explanation_hindi key_points_english key_points_hindi important_terms_english important_terms_hindi worked_examples_english worked_examples_hindi real_life_examples_english real_life_examples_hindi common_mistakes_english common_mistakes_hindi chapter_summary_english chapter_summary_hindi practice_questions_json content_source review_status";
            case "school_book_chapter_pages": return "chapter_page_id page_order source_document_page_number page_type page_title introduction_english introduction_hindi explanation_english explanation_hindi key_points_english key_points_hindi examples_english examples_hindi exercises_json summary_english summary_hindi raw_ocr_text";
            case "lesson_progress": return "education_board student_class subject_name chapter_title progress_percent is_completed last_studied_at completed_at";
            case "quiz_attempts": return "education_board student_class subject_name chapter_title correct_answers total_questions percentage attempted_at";
            case "smart_exam_results": return "attempt_id subject_name chapter_title total_questions correct_answers wrong_answers skipped_answers pending_review earned_marks total_marks score_percent duration_seconds elapsed_seconds submitted_at";
            default: return "";
        }
    }

    public static String scopeFor(String table) {
        if (table == null) return "";
        switch (table) {
            case "student_profiles": return "profile";
            case "school_curriculum_profiles": case "school_subjects": case "school_books": return "curriculum";
            case "school_book_chapters": case "school_book_chapter_contents": case "school_book_chapter_pages": return "digital_content";
            case "lesson_progress": return "progress";
            case "quiz_attempts": case "smart_exam_results": return "quiz_results";
            default: return "";
        }
    }

    public static Map<String, Object> project(String table, Map<String, ?> row) {
        if (table == null || row == null) return Collections.emptyMap();
        String allowed = fields(table);
        if (allowed.isEmpty()) return Collections.emptyMap();
        Map<String, Object> result = new LinkedHashMap<>();
        for (String key : allowed.split(" ")) {
            Object value = row.get(key);
            if (value instanceof String) {
                String text = (String) value;
                String lower = text.toLowerCase(Locale.ROOT).replace('\\','/')
                        .replace("%2f","/").replace("%5c","/").replace("%3a",":");
                // Never export a file reference or encoded asset in a nominal text field.
                if (lower.contains("data:image/") || lower.contains("data:application/pdf")
                        || lower.contains("data:application/octet-stream") || lower.contains("data:audio/")
                        || lower.contains("data:video/")
                        || lower.contains("file:/") || lower.contains("content:/")
                        || lower.contains("blob:") || lower.contains("/storage/")
                        || lower.startsWith("/data/") || lower.contains("/sdcard/")
                        || lower.contains("/data/user/") || lower.contains("/data/data/")) {
                    throw new IllegalArgumentException("Asset reference in digital field: " + key);
                }
                result.put(key, text);
            } else if (value instanceof Boolean || value instanceof Integer
                    || value instanceof Long || value instanceof Short || value instanceof Byte) {
                result.put(key, value);
            } else if (value instanceof Double && Double.isFinite((Double) value)) {
                result.put(key, value);
            } else if (value instanceof Float && Float.isFinite((Float) value)) {
                result.put(key, value);
            }
            // Unknown columns, nulls, binary bytes, arrays and arbitrary objects are not exported.
        }
        return Collections.unmodifiableMap(result);
    }
}
