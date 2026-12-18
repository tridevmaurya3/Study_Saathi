package com.tridev.studysaathi.backup;

/** Only known persisted document columns may carry device-specific file paths. */
public final class BackupAssetPolicy {
    private BackupAssetPolicy() {}
    /** App-owned user content, not transient auth/diagnostic/transfer state. */
    public static boolean isUserPreference(String name) {
        if(name==null)return false;
        if(name.startsWith("study_saathi_"))return !name.equals("study_saathi_backup_state")
                &&!name.equals("study_saathi_cloud_state")&&!name.startsWith("study_saathi_cloud_diagnostic")
                &&!name.startsWith("study_saathi_cloud_backup_test")&&!name.startsWith("study_saathi_firebase_ai_");
        if(name.matches("whiteboard_student_[1-9][0-9]*"))return true;
        switch(name){
            case "student_doubts": case "chapter_page_reader_preferences":
            case "school_directory_selections": case "focus_timer": return true;
            case "study_ai_overlay_preferences": case "study_ai_shared_sessions_v1":
            case "smart_companion_conversations": case "study_chat_display": case "ask_answer_actions_v1":
            case "student_knowledge_graph_v1": case "student_learning_style_memory_v1":
            case "recommended_revision_progress": case "citation_coverage_history":
            case "study_note_draft_v2": return true;
            default: return false;
        }
    }
    /** Keep timer preferences, never restore an old running alarm or permission prompt. */
    public static boolean isUserPreferenceKey(String name, String key) {
        if(!isUserPreference(name)||key==null)return false;
        if(!"focus_timer".equals(name))return true;
        return "study_minutes".equals(key)||"break_minutes".equals(key)
                ||"sound".equals(key)||"study".equals(key);
    }
    public static boolean isFileColumn(String column) {
        return "persistent_page_image_path".equals(column)
            || "local_cover_image_path".equals(column)
            || "scanned_cover_image_path".equals(column)
            || "local_book_file_path".equals(column)
            || "local_content_folder_path".equals(column);
    }
    public static String[] fileColumns(String table) {
        if ("school_book_chapter_pages".equals(table)) return new String[]{"persistent_page_image_path"};
        if ("school_books".equals(table)) return new String[]{"local_cover_image_path", "scanned_cover_image_path", "local_book_file_path"};
        return new String[0];
    }
    public static String primaryKey(String table) {
        switch(table) {
            case "student_profiles": case "school_curriculum_profiles": return "profile_id";
            case "lesson_progress": return "progress_key";
            case "quiz_attempts": return "attempt_id";
            case "doubt_history": return "history_id";
            case "school_subjects": return "subject_row_id";
            case "school_books": return "book_row_id";
            case "school_book_chapters": return "chapter_row_id";
            case "school_book_chapter_contents": return "content_row_id";
            case "school_book_chapter_pages": return "chapter_page_row_id";
            default: throw new IllegalArgumentException("Unknown table");
        }
    }
    public static String parentTable(String table) {
        switch(table) {
            case "school_curriculum_profiles": case "lesson_progress": case "quiz_attempts": case "doubt_history": return "student_profiles";
            case "school_subjects": return "school_curriculum_profiles";
            case "school_books": return "school_subjects";
            case "school_book_chapters": return "school_books";
            case "school_book_chapter_contents": case "school_book_chapter_pages": return "school_book_chapters";
            default: return "";
        }
    }
    public static String parentColumn(String table) {
        String parent=parentTable(table);
        return parent.isEmpty() ? "" : primaryKey(parent);
    }
    public static String identityColumn(String table) {
        switch(table) {
            case "student_profiles": return "created_at";
            case "school_subjects": return "subject_id";
            case "school_books": return "book_id";
            case "school_book_chapters": return "chapter_id";
            case "school_book_chapter_pages": return "chapter_page_id";
            case "quiz_attempts": return "attempted_at";
            case "doubt_history": return "created_at";
            default: return primaryKey(table);
        }
    }
}
