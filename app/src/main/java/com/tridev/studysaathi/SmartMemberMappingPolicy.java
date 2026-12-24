package com.tridev.studysaathi;

import java.util.*;

/**
 * Phase 4H offline contract candidate. Not an authentication authority.
 * Only a future trusted server may supply verified evidence; never turn a
 * directory preview or local cache into a grant. No source data mutations.
 */
final class SmartMemberMappingPolicy {
    static final boolean LIVE_ENABLED = false;
    private static final Set<String> SUPPORTED =
            Collections.unmodifiableSet(new HashSet<>(Arrays.asList("profile", "progress")));
    private static final long MAX_REVISION = 9007199254740991L;
    private SmartMemberMappingPolicy() {}

    static boolean id(String value) {
        return value != null && value.matches("[A-Za-z0-9_-]{1,128}");
    }
    static boolean opaque(String value) {
        return value != null && value.matches("[a-f0-9]{32}");
    }
    private static void require(boolean valid) {
        if (!valid) throw new IllegalArgumentException("Mapping unavailable");
    }
    private static Set<String> scopeSet(Collection<String> scopes) {
        require(scopes != null && !scopes.isEmpty() && scopes.size() <= SUPPORTED.size());
        Set<String> copy = new HashSet<>(scopes);
        require(copy.size() == scopes.size() && SUPPORTED.containsAll(copy));
        return Collections.unmodifiableSet(copy);
    }
    private static boolean revision(long v) { return v > 0 && v <= MAX_REVISION; }

    /** Stable identity only. Never names, email, class or raw Room IDs. */
    static final class Binding {
        final String family, owner, shared, guardian, child, student, link;
        Binding(String family, String owner, String shared, String guardian, String child,
                String student, String link) {
            require(id(family) && id(owner) && id(shared) && id(guardian) && id(child)
                    && !guardian.equals(child) && opaque(student) && opaque(link));
            this.family=family; this.owner=owner; this.shared=shared;
            this.guardian=guardian; this.child=child; this.student=student; this.link=link;
        }
        @Override public boolean equals(Object other) {
            if (!(other instanceof Binding)) return false;
            Binding b=(Binding)other;
            return family.equals(b.family) && owner.equals(b.owner) && shared.equals(b.shared)
                    && guardian.equals(b.guardian) && child.equals(b.child)
                    && student.equals(b.student) && link.equals(b.link);
        }
        @Override public int hashCode() {
            return Objects.hash(family, owner, shared, guardian, child, student, link);
        }
        boolean sameChild(Binding b) { return family.equals(b.family) && child.equals(b.child); }
        boolean sameStudent(Binding b) { return shared.equals(b.shared) && student.equals(b.student); }
    }

    /**
     * Inputs must be independently fetched from authoritative sources, not built
     * from client JSON. Current pilot permits the exact same verified shared UID
     * on both sides. Future multi-account pairing needs its own authorization.
     */
    static final class Evidence {
        final Binding binding;
        final long familyRevision;
        final boolean familyActive, ownerActive, childGranted, pairingActive, exactAccessPointer;
        final Set<String> approvedScopes;
        Evidence(Binding binding, long familyRevision, boolean familyActive, boolean ownerActive,
                 boolean childGranted, boolean pairingActive, boolean exactAccessPointer,
                 Collection<String> approvedScopes) {
            require(binding != null && revision(familyRevision));
            this.binding=binding; this.familyRevision=familyRevision; this.familyActive=familyActive;
            this.ownerActive=ownerActive; this.childGranted=childGranted;
            this.pairingActive=pairingActive; this.exactAccessPointer=exactAccessPointer;
            this.approvedScopes=scopeSet(approvedScopes);
        }
        boolean permits(Binding requested, long expectedRevision, Set<String> scopes) {
            return familyActive && ownerActive && childGranted && pairingActive && exactAccessPointer
                    && binding.equals(requested) && familyRevision == expectedRevision
                    && approvedScopes.containsAll(scopes);
        }
    }

    /** Append-only revisions/tombstones in future server storage; not a database row migration. */
    static final class Mapping {
        final Binding binding;
        final long generation, familyRevision;
        final Set<String> scopes;
        final boolean active;
        private Mapping(Binding binding, long generation, long familyRevision,
                        Set<String> scopes, boolean active) {
            this.binding=binding; this.generation=generation; this.familyRevision=familyRevision;
            this.scopes=scopes; this.active=active;
        }
    }

    /**
     * Evaluate in a trusted transaction against all current mappings in the
     * authority's uniqueness scope (including revoked tombstones). Prior
     * mapping remains untouched on failure; no source student is created.
     */
    static Mapping approve(List<Mapping> current, Binding requested, Evidence evidence,
                           long reviewedFamilyRevision, Collection<String> requestedScopes,
                           boolean explicitOwnerApproval, boolean explicitStudyApproval) {
        Set<String> scopes=scopeSet(requestedScopes);
        require(current != null && requested != null && evidence != null
                && explicitOwnerApproval && explicitStudyApproval
                && evidence.permits(requested, reviewedFamilyRevision, scopes));
        Mapping identical=null;
        long generation=0;
        for (Mapping m:current) {
            require(m != null && revision(m.generation));
            if (m.binding.sameChild(requested) || m.binding.sameStudent(requested)) {
                generation=Math.max(generation,m.generation);
                if (m.active) {
                    require(m.binding.equals(requested) && m.familyRevision==reviewedFamilyRevision
                            && m.scopes.equals(scopes) && identical==null);
                    identical=m;
                }
            }
        }
        if (identical != null) return identical; // retry without duplicate
        require(generation < MAX_REVISION);
        return new Mapping(requested,generation+1,reviewedFamilyRevision,scopes,true);
    }

    /** Unlink only the exact reviewed mapping. Keep a tombstone; never delete source records. */
    static Mapping revoke(Mapping current, long expectedGeneration, Binding reviewed,
                          boolean authorizedOwner) {
        require(current != null && authorizedOwner && current.binding.equals(reviewed)
                && current.generation == expectedGeneration && revision(expectedGeneration));
        if (!current.active) return current;
        require(expectedGeneration < MAX_REVISION);
        return new Mapping(current.binding, expectedGeneration+1, current.familyRevision,
                current.scopes, false);
    }

    /**
     * Future worker authorization predicate; no authorization from saved mapping alone.
     * Both live checks and exact pointers must be reverified before every publication/read.
     */
    static Set<String> effectiveScopes(Mapping mapping, Evidence fresh, long expectedGeneration) {
        if (mapping==null || fresh==null || !mapping.active || expectedGeneration!=mapping.generation
                || !fresh.permits(mapping.binding,mapping.familyRevision,mapping.scopes))
            return Collections.emptySet();
        return mapping.scopes;
    }
    static boolean maySync(Mapping mapping, Evidence fresh, long expectedGeneration, String scope) {
        return SUPPORTED.contains(scope) && effectiveScopes(mapping,fresh,expectedGeneration).contains(scope);
    }
}
