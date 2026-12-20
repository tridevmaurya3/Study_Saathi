package com.tridev.studysaathi.family;

/** An extended operation may acknowledge its exact base or its own next revision,
 * never silently adopt a later revision merely because the text happens to match. */
final class DigitalStudyRevisionFence {
    enum Decision { ACKNOWLEDGE, WRITE_NEXT, CONFLICT }
    private DigitalStudyRevisionFence(){}
    static Decision decide(long expected,long actual,Boolean remoteDeleted,boolean deleted,boolean hashMatches){
        if(expected<0||actual<0||actual==Long.MAX_VALUE||expected==Long.MAX_VALUE)return Decision.CONFLICT;
        if(actual==0)return expected==0&&!deleted?Decision.WRITE_NEXT:Decision.CONFLICT;
        if(remoteDeleted==null)return Decision.CONFLICT;
        if(remoteDeleted&&!deleted)return Decision.CONFLICT; // Restoring a deleted identity needs explicit reconciliation.
        if(remoteDeleted==deleted&&hashMatches&&(actual==expected||actual==expected+1))
            return Decision.ACKNOWLEDGE;
        if(actual==expected)return Decision.WRITE_NEXT;
        return Decision.CONFLICT;
    }
}
