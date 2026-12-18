package com.tridev.studysaathi.data.content.structured;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Presentation only: keep original questions, numbers, ordering and blanks. */
public final class ExerciseLayout {
    private ExerciseLayout() {}
    private static final Pattern TIME=Pattern.compile("^(.+?)\\s*(?:[:–—-]\\s*)?([0-9०-९]{1,2}:[0-9०-९]{2}\\s*(?:a\\.?m\\.?|p\\.?m\\.?))$",Pattern.CASE_INSENSITIVE);
    private static final Pattern LABEL=Pattern.compile("^\\(?[क-हa-zA-Z]\\)\\s+.+");
    private static final Pattern SCHEDULE=Pattern.compile("(?iu)^(?:समय[-– ]?सारिणी|time[- ]?table|schedule)\\s*[:ः]?\\s*(.*)$");
    /** Group only an unmistakably wrapped numbered question, retaining original words.
     * Explicit subquestions, options, tables, formula lines and isolated numerals remain separate. */
    public static List<String> sourceEntries(String input) {
        List<String> out=new ArrayList<>();
        if(input==null)return out;
        for(String raw:input.split("\\R",-1)){
            String line=raw.trim();
            if(line.isEmpty())continue;
            boolean boundary=line.matches("(?iu)^(?:[0-9०-९]+[.):]|\\([\\p{L}0-9०-९]+\\)|[•●▪]|[-–]|question|प्रश्न|वाक्य|समय[-– ]?सारिणी|table|time[- ]?table|match|choose|fill).*");
            if(!out.isEmpty()){
                int last=out.size()-1;String prev=out.get(last);
                boolean numbered=prev.matches("(?s)^(?:[0-9०-९]+[.):]|\\([\\p{L}0-9०-९]+\\))\\s+.*");
                boolean prose=line.matches(".*\\p{L}.*")&&!line.contains("\t")&&!line.contains("=")&&!line.contains("____");
                if(numbered&&!boundary&&prose&&!prev.contains("____")&&!prev.contains("=")&&!prev.contains("\t")
                        &&!prev.matches(".*[।.!?॥:ः]$")&&!TIME.matcher(prev).matches()){
                    out.set(last,prev+" "+line);continue;
                }
            }
            out.add(line);
        }
        return out;
    }
    public static String format(List<String> input) {
        List<String> lines=new ArrayList<>();
        for(String part:input)for(String line:part.split("\\R")){
            String s=line.trim(); if(s.isEmpty())continue;
            // Remove only adjacent exact duplicates, never similar questions/numeric values.
            if(!lines.isEmpty()&&lines.get(lines.size()-1).equals(s))continue;
            Matcher heading=SCHEDULE.matcher(s);
            if(heading.matches()&&!heading.group(1).trim().isEmpty()){
                lines.add(s.substring(0,s.length()-heading.group(1).length()).trim());
                lines.add(heading.group(1).trim());
            }else lines.add(s);
        }
        List<String> out=new ArrayList<>();
        for(int i=0;i<lines.size();){
            int j=i;
            List<String> rows=new ArrayList<>();
            while(j<lines.size()){
                Matcher m=TIME.matcher(lines.get(j));
                if(!m.matches()||!LABEL.matcher(m.group(1).trim()).matches())break;
                String name=m.group(1).trim().replaceAll("[–—:-]+$","").trim();
                rows.add(name+"\t"+m.group(2));j++;
            }
            if(rows.size()>=2){
                out.add(String.join("\n",rows));i=j;
            }else{
                out.add(lines.get(i));i++;
            }
        }
        return String.join("\n\n",out);
    }
}
