package com.tridev.studysaathi;

import java.util.*;

/**
 * UI-facing mapping review state (inactive candidate).
 * No network, saved user credentials, database writes or background scheduling.
 * Only an authenticated transport may construct server responses in the future.
 */
final class MappingReviewFlow {
    enum Stage { DISABLED, SELECT, REVIEW, PENDING, MAPPED, REVOKED, UNAVAILABLE }
    private Stage stage;
    private final boolean enabled;
    private SmartMemberMappingPolicy.Binding selection;
    private Set<String> scopes=Collections.emptySet();
    private long generation, revision, deadline;

    MappingReviewFlow(boolean enabled) {
        this.enabled=enabled;
        stage=enabled?Stage.SELECT:Stage.DISABLED;
    }
    Stage stage() { return stage; }
    boolean mayConfirm(long elapsed) { return enabled&&stage==Stage.REVIEW&&elapsed>=0&&elapsed<deadline; }
    boolean mayShowSync() { return enabled&&stage==Stage.MAPPED&&generation>0; }
    void review(SmartMemberMappingPolicy.Binding binding, Collection<String> requested,
                long verifiedRevision,long expiresElapsed,long elapsed) {
        if(!enabled||stage!=Stage.SELECT||binding==null||requested==null||requested.isEmpty()||
                requested.size()>2||new HashSet<>(requested).size()!=requested.size()||
                !Arrays.asList("profile","progress").containsAll(requested)||
                verifiedRevision<=0||elapsed<0||expiresElapsed<=elapsed||
                expiresElapsed-elapsed>120000L) { unavailable(); return; }
        selection=binding;
        scopes=Collections.unmodifiableSet(new HashSet<>(requested));
        revision=verifiedRevision;deadline=expiresElapsed;stage=Stage.REVIEW;
    }
    boolean confirm(boolean explicit,long elapsed) {
        if(!explicit||!mayConfirm(elapsed)) { unavailable(); return false; }
        stage=Stage.PENDING;return true;
    }
    void serverApproved(SmartMemberMappingPolicy.Binding exact,Collection<String> approved,
                        long verifiedRevision,long newGeneration) {
        if(!enabled||stage!=Stage.PENDING||!Objects.equals(selection,exact)||
                approved==null||!scopes.equals(new HashSet<>(approved))||approved.size()!=scopes.size()||
                revision!=verifiedRevision||newGeneration<=0||newGeneration>9007199254740991L) {
            unavailable();return;
        }
        generation=newGeneration;stage=Stage.MAPPED;
    }
    void revoked(long next) {
        if(!enabled||stage!=Stage.MAPPED||next<=generation) { unavailable();return; }
        clear();stage=Stage.REVOKED;
    }
    void sessionChanged() { unavailable(); }
    private void clear(){selection=null;scopes=Collections.emptySet();generation=0;revision=0;deadline=0;}
    private void unavailable(){clear();stage=enabled?Stage.UNAVAILABLE:Stage.DISABLED;}
}
