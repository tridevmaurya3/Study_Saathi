package com.tridev.studysaathi.family;

import java.util.Locale;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

/** Projects only the educational values understood by the existing exercise reader. */
final class DigitalStudyExerciseProjection {
    private static final int MAX_DEPTH=12;
    private static final String[] TEXT_KEYS={"question","question_hindi","question_english","text",
            "instruction","title","answer","answer_hindi","answer_english","explanation","type","source"};
    private static final String[] CHILD_KEYS={"options","choices","items","questions","exercises","children"};
    private static final Pattern PRIVATE_REFERENCE=Pattern.compile(
            "(?i)(?:\\b(?:file|content):/|\\bblob:|\\bdata:(?:image/|application/|audio/|video/)|" +
            "/(?:storage|sdcard|data/data|data/user|mnt/sdcard)/|(?:^|\\s)[a-z]:/|" +
            "(?:%2f|%5c)(?:storage|sdcard|data)(?:%2f|%5c)|(?:file|content)%3a)");
    private DigitalStudyExerciseProjection(){}

    static void requireDigitalText(String text) {
        if(text==null||text.length()>DigitalStudyTextChunks.MAX_RECORD_BYTES)
            throw new IllegalArgumentException("Digital text exceeds supported bounds");
        String normalized=text.toLowerCase(Locale.ROOT).replace('\\','/');
        if(PRIVATE_REFERENCE.matcher(normalized).find())
            throw new IllegalArgumentException("Private file reference in educational content");
    }

    static String project(String stored) {
        if(stored==null||stored.trim().isEmpty())return "[]";
        if(stored.length()>DigitalStudyTextChunks.MAX_RECORD_BYTES)
            throw new IllegalArgumentException("Exercise data exceeds supported bounds");
        String trimmed=stored.trim();
        try {
            if(!trimmed.startsWith("[")&&!trimmed.startsWith("{")) {
                // Legacy reader also accepts plain exercise text; retain it losslessly.
                requireDigitalText(stored);
                return new JSONArray().put(stored).toString();
            }
            requireBoundedNesting(trimmed);
            JSONTokener parser=new JSONTokener(trimmed);
            Object value=parser.nextValue();
            if(parser.nextClean()!=0)throw new IllegalArgumentException("Trailing exercise data");
            Object safe=copy(value,0);
            return safe instanceof JSONArray?safe.toString():new JSONArray().put(safe).toString();
        } catch(JSONException e) {
            throw new IllegalArgumentException("Invalid structured exercise data",e);
        }
    }

    /** Bound nesting before invoking Android's recursive JSON parser. */
    private static void requireBoundedNesting(String text) {
        int depth=0;
        char quote=0;
        boolean escaped=false;
        for(int i=0;i<text.length();i++){
            char c=text.charAt(i);
            if(quote!=0){
                if(escaped)escaped=false;
                else if(c=='\\')escaped=true;
                else if(c==quote)quote=0;
            }else if(c=='"'||c=='\'')quote=c;
            else if(c=='['||c=='{'){
                if(++depth>MAX_DEPTH+1)throw new IllegalArgumentException("Exercise nesting exceeds supported bounds");
            }else if(c==']'||c=='}'){
                if(--depth<0)throw new IllegalArgumentException("Invalid exercise structure");
            }
        }
        if(depth!=0||quote!=0)throw new IllegalArgumentException("Invalid exercise structure");
    }

    private static Object copy(Object value,int depth)throws JSONException {
        if(depth>MAX_DEPTH)throw new IllegalArgumentException("Exercise nesting exceeds supported bounds");
        if(value instanceof String){requireDigitalText((String)value);return value;}
        if(value instanceof Number) {
            if(!Double.isFinite(((Number)value).doubleValue()))throw new IllegalArgumentException("Invalid numeric exercise value");
            return value;
        }
        if(value instanceof JSONArray) {
            JSONArray source=(JSONArray)value,result=new JSONArray();
            for(int i=0;i<source.length();i++) {
                Object item=source.get(i);
                if(item!=JSONObject.NULL)result.put(copy(item,depth+1));
            }
            return result;
        }
        if(value instanceof JSONObject) {
            JSONObject source=(JSONObject)value,result=new JSONObject();
            for(String key:TEXT_KEYS) {
                Object v=source.opt(key);
                if(v==null||v==JSONObject.NULL)continue;
                if("source".equals(key)&&!java.util.Arrays.asList("BOOK_PAGE_OCR","PARENT_MANUAL",
                        "AI_GENERATED","AI_AND_OCR","AUTHORIZED_IMPORT").contains(v))continue;
                if(!(v instanceof String)&&!(v instanceof Number))
                    throw new IllegalArgumentException("Invalid educational text field");
                result.put(key,copy(v,depth+1));
            }
            for(String key:CHILD_KEYS) {
                Object v=source.opt(key);
                if(v!=null&&v!=JSONObject.NULL)result.put(key,copy(v,depth+1));
            }
            if(result.length()==0&&source.length()>0)
                throw new IllegalArgumentException("Unknown exercise structure");
            return result;
        }
        throw new IllegalArgumentException("Unsupported exercise value");
    }
}
