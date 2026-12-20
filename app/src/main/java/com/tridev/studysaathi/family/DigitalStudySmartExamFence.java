package com.tridev.studysaathi.family;

import java.util.Map;

/** Compare only an already validated Smart Exam projection with its queued
 * immutable snapshot. Android JSON may parse small integral values as Integer
 * instead of Long; that does not change the canonical numeric payload. */
final class DigitalStudySmartExamFence {
    private DigitalStudySmartExamFence(){}
    static boolean same(Map<String,?> queued,Map<String,?> projected){
        if(queued==null||projected==null||projected.isEmpty()||!queued.keySet().equals(projected.keySet()))return false;
        for(String k:projected.keySet()){
            Object a=queued.get(k),b=projected.get(k);
            if(a instanceof String&&b instanceof String){
                if(!a.equals(b))return false;
            }else if(integral(a)&&integral(b)){
                if(((Number)a).longValue()!=((Number)b).longValue())return false;
            }else return false;
        }
        return true;
    }
    private static boolean integral(Object v){return v instanceof Integer||v instanceof Long;}
}
