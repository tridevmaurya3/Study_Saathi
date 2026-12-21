package com.tridev.studysaathi.registry;

import java.util.Collection;

/** Local read-only candidate check. Never proves family ownership or saves a mapping. */
public final class LocalMappingReadiness {
    private LocalMappingReadiness(){}
    public enum Result { SELECT_STUDENT, STALE_OR_AMBIGUOUS, AWAITING_FAMILY_VERIFICATION }
    public static Result inspect(long id,long createdAt,Collection<StudentMappingPlanner.LocalStudent> rows){
        if(id<=0||createdAt<=0)return Result.SELECT_STUDENT;
        if(rows==null)return Result.STALE_OR_AMBIGUOUS;
        int matches=0;
        for(StudentMappingPlanner.LocalStudent row:rows){
            if(row==null)return Result.STALE_OR_AMBIGUOUS;
            if(row.profileId==id){
                if(row.createdAt!=createdAt)return Result.STALE_OR_AMBIGUOUS;
                matches++;
            }
        }
        return matches==1?Result.AWAITING_FAMILY_VERIFICATION:Result.STALE_OR_AMBIGUOUS;
    }
}
