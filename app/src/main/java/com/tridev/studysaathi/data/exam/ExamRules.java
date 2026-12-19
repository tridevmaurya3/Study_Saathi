package com.tridev.studysaathi.data.exam;

import java.io.Serializable;
import java.text.Normalizer;
import java.util.*;

public final class ExamRules {
    private ExamRules() {}
    public static boolean isExamRequest(String text) {
        String s=normalize(text);
        if(s.contains("mock test")||s.contains("timed test")||s.contains("timed quiz")||s.contains("practice exam")||s.contains("smart exam")||s.contains("मॉक टेस्ट")||s.contains("समयबद्ध परीक्षा")||s.contains("मॉक परीक्षा")||s.contains("टाइम्ड टेस्ट")) {
            return !s.matches("(?s).*(?:what is|meaning of|क्या है|का अर्थ|कैसे बनाएं|explain mock test).*");
        }
        return false;
    }
    public static String normalize(String s) {
        return Normalizer.normalize(s==null?"":s,Normalizer.Form.NFC).trim().replaceAll("\\s+"," ").toLowerCase(Locale.ROOT);
    }
    public static int marksAt(int index,int count,int total) {
        if(count<1||total<count||index<0||index>=count)throw new IllegalArgumentException("Invalid marks");
        return total/count+(index<total%count?1:0);
    }
    public static final class Question implements Serializable {
        private static final long serialVersionUID=1L;
        public final String text,type,correct,explanation,evidence;
        public final List<String> options;
        public final int marks,page;
        public Question(String text,String type,List<String> options,String correct,String explanation,int marks,int page,String evidence){
            this.text=text;this.type=type;this.options=Collections.unmodifiableList(new ArrayList<>(options));this.correct=correct;this.explanation=explanation;this.marks=marks;this.page=page;this.evidence=evidence;
        }
    }
    public static final class Session implements Serializable {
        private static final long serialVersionUID=1L;
        public final List<Question> questions;
        public final String subject,chapter;
        public final int durationSeconds;
        public final long deadlineMs;
        public final String[] answers;
        public final boolean[] review;
        public int index;
        public boolean submitted;
        public long submittedAt;
        // Bound at exam generation; serialized along with the session across recreation.
        public String resultId;
        public String resultHostKey; // Optional local provenance; old serialized sessions remain unbound.
        public long resultProfileId, resultProfileCreatedAt, resultSubmittedWallTime;
        public Session(List<Question> questions,String subject,String chapter,int durationSeconds,long now){
            if(questions.isEmpty()||durationSeconds<=0)throw new IllegalArgumentException("Empty exam");
            this.questions=Collections.unmodifiableList(new ArrayList<>(questions));this.subject=subject;this.chapter=chapter;this.durationSeconds=durationSeconds;
            deadlineMs=now+durationSeconds*1000L; answers=new String[questions.size()]; review=new boolean[questions.size()];
        }
        public long remaining(long now){return Math.max(0L,(deadlineMs-now+999)/1000);}
        public boolean answer(int i,String value,long now){if(submitted||remaining(now)==0)return false;answers[i]=value;return true;}
        public boolean mark(int i,long now){if(submitted||remaining(now)==0)return false;review[i]=!review[i];return true;}
        public void submit(long now){if(!submitted){submitted=true;submittedAt=Math.min(now,deadlineMs);}}
        public boolean answered(int i){return answers[i]!=null&&!answers[i].trim().isEmpty();}
        public boolean correct(int i){return answered(i)&&normalize(answers[i]).equals(normalize(questions.get(i).correct));}
        public boolean pending(int i){return answered(i)&&!correct(i)&&"written".equals(questions.get(i).type);}
        public int total(){int n=0;for(Question q:questions)n+=q.marks;return n;}
        public int earned(){int n=0;for(int i=0;i<questions.size();i++)if(correct(i))n+=questions.get(i).marks;return n;}
        public int correctCount(){int n=0;for(int i=0;i<questions.size();i++)if(correct(i))n++;return n;}
        public int skipped(){int n=0;for(int i=0;i<questions.size();i++)if(!answered(i))n++;return n;}
        public int pendingCount(){int n=0;for(int i=0;i<questions.size();i++)if(pending(i))n++;return n;}
    }
}
