package com.tridev.studysaathi.data.notes;
import java.util.*;
import java.nio.charset.StandardCharsets;
public final class StudyNoteRules {
 private StudyNoteRules(){}
 public static String legacyPart(String s){return (s==null?"":s.trim()).toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+","_");}
 public static String legacyPrefix(long profile){return "profile_"+profile+"_subject_";}
 public static String legacyKey(long profile,String subject,String chapter){return legacyPrefix(profile)+legacyPart(subject)+"_chapter_"+legacyPart(chapter);}
 public static String legacyId(String key){return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString();}
 public static boolean belongs(long active,long owner){return active>0&&active==owner;}
 public static int uniqueMatch(List<String> keys,String target){int hit=-1;for(int i=0;i<keys.size();i++)if(target.equals(keys.get(i))){if(hit>=0)return -1;hit=i;}return hit;}
 public static int total(String text){int n=0;for(String line:text.split("\\n"))if(line.startsWith("[ ] ")||line.startsWith("[x] "))n++;return n;}
 public static int done(String text){int n=0;for(String line:text.split("\\n"))if(line.startsWith("[x] "))n++;return n;}
 public static int progress(String text){int t=total(text);return t==0?0:100*done(text)/t;}
 public static String toggle(String text,int index,boolean checked){String[] rows=text.split("\\n",-1);if(index<0||index>=rows.length||!(rows[index].startsWith("[ ] ")||rows[index].startsWith("[x] ")))return text;rows[index]=(checked?"[x] ":"[ ] ")+rows[index].substring(4);return String.join("\n",rows);}
 public static String clearDone(String text){List<String> rows=new ArrayList<>();for(String s:text.split("\\n",-1))if(!s.startsWith("[x] "))rows.add(s);return String.join("\n",rows);}
}
