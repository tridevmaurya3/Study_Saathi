package com.tridev.studysaathi.family;

import java.util.*;

/** Online candidate scope boundary. Smart Exam summaries are not staged by
 * the receipt-bound local worker yet; never drain legacy smart-exam entries. */
final class DigitalStudyPublicationPolicy {
    private DigitalStudyPublicationPolicy(){}
    static boolean enabled(){return false;} // requires isolated service/device acceptance
    static List<String> allowedScopes(List<?> server,List<?> consent){
        if(server==null||consent==null)return Collections.emptyList();
        List<String> allowed=new ArrayList<>();
        for(String scope:new String[]{"curriculum","digital_content","quiz_results"})
            if(server.contains(scope)&&consent.contains(scope))allowed.add(scope);
        if(!allowed.contains("curriculum"))allowed.remove("digital_content");
        return Collections.unmodifiableList(allowed);
    }
    static boolean permits(String table,List<?> consent,List<?> server){
        if(table==null||consent==null||server==null)return false;
        List<String> allowed=allowedScopes(server,consent);
        switch(table){
            case "school_curriculum_profiles":case "school_subjects":case "school_books":return allowed.contains("curriculum");
            case "school_book_chapters":case "school_book_chapter_contents":case "school_book_chapter_pages":return allowed.contains("digital_content");
            case "quiz_attempts":return allowed.contains("quiz_results");
            default:return false;
        }
    }
    static boolean sameIdentity(String project,String owner,String link,String student,String expectedProject,String expectedOwner,String expectedLink,String expectedStudent){
        return project!=null&&project.equals(expectedProject)&&owner!=null&&owner.equals(expectedOwner)
                &&link!=null&&link.equals(expectedLink)&&student!=null&&student.equals(expectedStudent);
    }
}
