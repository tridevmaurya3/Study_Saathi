package com.tridev.studysaathi.family;

import java.util.*;

/** Extended local selection and online candidate scope boundary.
 * Smart Exam requires its own local opt-in and a server quiz grant. */
final class DigitalStudyPublicationPolicy {
    static final String SMART_EXAM="smart_exam_results"; // local-only consent category, not a Firestore scope
    private DigitalStudyPublicationPolicy(){}
    static boolean enabled(){return false;} // requires isolated service/device acceptance
    static List<String> allowedScopes(List<?> server,List<?> consent){
        if(server==null||consent==null)return Collections.emptyList();
        List<String> allowed=new ArrayList<>();
        for(String scope:new String[]{"curriculum","digital_content","quiz_results"})
            if(server.contains(scope)&&consent.contains(scope))allowed.add(scope);
        if(!allowed.contains("curriculum"))allowed.remove("digital_content");
        if(server.contains("quiz_results")&&consent.contains(SMART_EXAM))allowed.add(SMART_EXAM);
        return Collections.unmodifiableList(allowed);
    }
    /** Translate ONLY a local selection to the existing server grant vocabulary.
     * Never synthesize local Smart Exam consent from a broad quiz grant. */
    static List<String> remoteScopes(List<?> local){
        if(local==null)return Collections.emptyList();
        List<String> result=new ArrayList<>();
        for(String scope:new String[]{"curriculum","digital_content","quiz_results"})
            if(local.contains(scope)||("quiz_results".equals(scope)&&local.contains(SMART_EXAM)))result.add(scope);
        return Collections.unmodifiableList(result);
    }
    static boolean permits(String table,List<?> consent,List<?> server){
        if(table==null||consent==null||server==null)return false;
        List<String> allowed=allowedScopes(server,consent);
        switch(table){
            case "school_curriculum_profiles":case "school_subjects":case "school_books":return allowed.contains("curriculum");
            case "school_book_chapters":case "school_book_chapter_contents":case "school_book_chapter_pages":return allowed.contains("digital_content");
            case "quiz_attempts":return allowed.contains("quiz_results");
            case SMART_EXAM:return allowed.contains(SMART_EXAM);
            default:return false;
        }
    }
    private static boolean component(String value){
        return value!=null&&!value.trim().isEmpty()&&value.indexOf('/')<0
                &&!".".equals(value)&&!"..".equals(value);
    }
    static boolean sameIdentity(String project,String owner,String link,String student,String expectedProject,String expectedOwner,String expectedLink,String expectedStudent){
        return component(project)&&project.equals(expectedProject)&&component(owner)&&owner.equals(expectedOwner)
                &&component(link)&&link.equals(expectedLink)&&component(student)&&student.equals(expectedStudent);
    }
}
