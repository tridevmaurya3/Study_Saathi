package com.tridev.studysaathi.data.learning;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.ArrayList;

/** Do not interpret Digital Ink ranking scores as percentage probabilities. */
public final class WhiteboardRecognitionPolicy {
    public static final float MIN_CONFIDENCE=.95f;
    private WhiteboardRecognitionPolicy(){}
    public static final class Decision {
        public final String text; public final float confidence; public final boolean verified;
        public final List<String> candidates;
        Decision(String text,float confidence,boolean verified,List<String> candidates){
            this.text=text;this.confidence=confidence;this.verified=verified;this.candidates=candidates;
        }
    }
    private static String key(String s) {
        if(s==null)return "";
        // Preserve actual word boundaries; only compare normalized mathematical expressions.
        String normalized=WhiteboardMathEvaluator.normalize(s);
        if(normalized.matches("[0-9.x+\\-*/()^%=√]+")) return normalized;
        return s.trim().replaceAll("\\s+"," ");
    }
    public static Decision decide(List<String> ink, String ocr, float confidence) {
        LinkedHashSet<String> all=new LinkedHashSet<>();
        for(String candidate:ink) if(candidate!=null&&!candidate.trim().isEmpty())all.add(candidate.trim());
        if(ocr!=null&&!ocr.trim().isEmpty())all.add(ocr.trim());
        String first=all.isEmpty()?"":all.iterator().next();
        boolean agree=!ink.isEmpty() && ink.get(0)!=null && !ink.get(0).trim().isEmpty()
                && !first.isEmpty() && key(ink.get(0)).equals(key(ocr));
        boolean verified=agree && Float.isFinite(confidence) && confidence>=MIN_CONFIDENCE && confidence<=1f;
        return new Decision(first,agree?confidence:-1f,verified,new ArrayList<>(all));
    }
}
