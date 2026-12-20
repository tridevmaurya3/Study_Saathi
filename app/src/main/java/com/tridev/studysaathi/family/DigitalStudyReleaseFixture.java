package com.tridev.studysaathi.family;
import java.util.*;

/** Separate synthetic namespace. Release pilot never reads or exports restored educational rows. */
final class DigitalStudyReleaseFixture {
    static final String STUDENT="Integration Test Student";
    private DigitalStudyReleaseFixture(){}
    static String namespace(String project,String owner,boolean releaseTest){return project+(releaseTest?":release-test:":":")+owner;}
    static Map<String,Object> row(String table){
        Map<String,Object> result=new LinkedHashMap<>();
        if("student_profiles".equals(table)){
            result.put("student_name",STUDENT);result.put("education_board","TEST");result.put("student_class","6");
            result.put("study_medium","English");result.put("explanation_language","English");result.put("is_active",1);
        }else if("lesson_progress".equals(table)){
            result.put("education_board","TEST");result.put("student_class","6");result.put("subject_name","Test Mathematics");
            result.put("chapter_title","Synthetic Fractions");result.put("progress_percent",25);result.put("is_completed",0);
        }
        return result;
    }
    static boolean matches(String table,Map<String,?> value){
        Map<String,Object> expected=row(table);
        if(expected.isEmpty()||value==null||!expected.keySet().equals(value.keySet()))return false;
        for(String key:expected.keySet()){
            Object a=expected.get(key),b=value.get(key);
            if(a instanceof Number){if(!(b instanceof Number)||Double.compare(((Number)a).doubleValue(),((Number)b).doubleValue())!=0)return false;}
            else if(!a.equals(b))return false;
        }
        return true;
    }
}
