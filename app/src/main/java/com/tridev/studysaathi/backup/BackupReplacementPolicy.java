package com.tridev.studysaathi.backup;

import java.util.LinkedHashSet;
import java.util.Set;

/** Pure rotation rule: only a verified, durably recorded successor permits cleanup. */
public final class BackupReplacementPolicy {
    private BackupReplacementPolicy(){}
    public static Set<String> pendingAfterVerified(String current,Set<String> pending,String successor){
        if(successor==null||successor.isEmpty())throw new IllegalArgumentException("Missing verified successor");
        Set<String> result=new LinkedHashSet<>(pending);
        if(current!=null&&!current.isEmpty()&&!current.equals(successor))result.add(current);
        result.remove(successor);
        return result;
    }
    public static boolean mayDelete(String verifiedCurrent,String candidate,Set<String> pending){
        return verifiedCurrent!=null&&!verifiedCurrent.isEmpty()&&candidate!=null
                &&!candidate.isEmpty()&&!verifiedCurrent.equals(candidate)&&pending.contains(candidate);
    }
}
