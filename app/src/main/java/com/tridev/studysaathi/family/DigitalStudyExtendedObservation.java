package com.tridev.studysaathi.family;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Candidate scope-to-Room observation plan, without registering an observer.
 * Both locally confirmed and server-verified scopes must be supplied; this
 * planner is not an authorization decision and cannot start a worker.
 */
final class DigitalStudyExtendedObservation {
    private DigitalStudyExtendedObservation(){}

    static Set<String> tables(List<?> verified,List<?> confirmed){
        List<String> scopes=DigitalStudyExtendedStaging.allowedScopes(verified,confirmed);
        Set<String> tables=new LinkedHashSet<>();
        if(!scopes.isEmpty())tables.add("student_profiles"); // exact identity/restore changes
        if(scopes.contains("curriculum")){
            tables.add("school_curriculum_profiles");
            tables.add("school_subjects");
            tables.add("school_books");
        }
        if(scopes.contains("digital_content")){
            tables.add("school_book_chapters");
            tables.add("school_book_chapter_contents");
            tables.add("school_book_chapter_pages");
        }
        if(scopes.contains("quiz_results"))tables.add("quiz_attempts");
        // Smart Exam summaries are SharedPreferences, not a Room table.
        // A consent-aware source hook will be required after host provenance.
        return Collections.unmodifiableSet(tables);
    }

    static boolean relevant(List<?> verified,List<?> confirmed,Set<String> invalidated){
        if(invalidated==null||invalidated.isEmpty())return false;
        for(String table:tables(verified,confirmed))if(invalidated.contains(table))return true;
        return false;
    }
}
