package com.tridev.studysaathi.data.content.structured;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

/** Read both legacy OCR and typed exercise payloads without leaking raw JSON. */
public final class ExercisePresentation {
    private ExercisePresentation() {}
    public static String display(String stored) { return display(stored, null); }
    public static String display(String stored, Boolean hindi) {
        if(stored==null||stored.trim().isEmpty())return "";
        String s=stored.trim();
        if(!s.startsWith("[")&&!s.startsWith("{"))return ExerciseLayout.format(java.util.Collections.singletonList(s));
        try {
            List<String> lines=new ArrayList<>();
            collect(new JSONTokener(s).nextValue(),lines,0,hindi);
            return ExerciseLayout.format(lines);
        }catch(Exception malformed){
            return "Exercise text could not be read. Please review the original scanned page.";
        }
    }
    private static void collect(Object value,List<String> lines,int depth,Boolean hindi) {
        if(depth>12||value==null||value==JSONObject.NULL)return;
        if(value instanceof JSONArray){
            JSONArray arr=(JSONArray)value;
            for(int i=0;i<arr.length();i++)collect(arr.opt(i),lines,depth+1,hindi);
        }else if(value instanceof JSONObject){
            JSONObject obj=(JSONObject)value;
            String q=hindi==null?first(obj,"question","text","question_hindi","question_english","instruction","title"):first(obj,hindi?"question_hindi":"question_english","question","text","instruction","title",hindi?"question_english":"question_hindi");
            if(!q.isEmpty())lines.add(q);
            for(String key:new String[]{"options","choices","items","questions","exercises","children"})collect(obj.opt(key),lines,depth+1,hindi);
        }else if(value instanceof String){
            String str=((String)value).trim();if(!str.isEmpty())lines.add(str);
        }else if(value instanceof Number){lines.add(value.toString());}
    }
    private static String first(JSONObject obj,String... keys){
        for(String key:keys){Object v=obj.opt(key);if(v instanceof String&&!((String)v).trim().isEmpty())return ((String)v).trim();}
        return "";
    }
    /** Suppress supplemental sections only if all readable content is already in the primary source. */
    public static String supplemental(String content,String primary){
        if(content==null||content.trim().isEmpty())return "";
        String base=normalize(primary);
        if(base.isEmpty())return content;
        for(String line:content.split("\\R")){
            String value=normalize(line);
            if(!value.isEmpty()&&!base.contains(value))return content;
        }
        return "";
    }
    private static String normalize(String s){
        return s==null?"":s.replaceAll("[\\s\\t]+"," ").trim();
    }
}
