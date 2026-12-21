package com.tridev.studysaathi.registry;

import java.util.*;

/**
 * Plans (does not apply) an explicitly confirmed mapping to an existing local student.
 * The caller must provide a server-authorized CHILD identity and revalidate it before
 * applying any future transaction. Email and display name are never identifiers.
 */
public final class StudentMappingPlanner {
    private StudentMappingPlanner() {}

    public enum Result { READY, ALREADY_MAPPED, CONFIRMATION_REQUIRED, CONFLICT, STALE_OR_FOREIGN }

    public static final class LocalStudent {
        public final long profileId;
        public final long createdAt;
        public LocalStudent(long profileId, long createdAt) {
            if (profileId <= 0 || createdAt <= 0) throw new IllegalArgumentException("Invalid local identity");
            this.profileId = profileId;
            this.createdAt = createdAt;
        }
        @Override public boolean equals(Object other) {
            if (!(other instanceof LocalStudent)) return false;
            LocalStudent student = (LocalStudent) other;
            return profileId == student.profileId && createdAt == student.createdAt;
        }
        @Override public int hashCode() { return Objects.hash(profileId, createdAt); }
    }

    public static final class Binding {
        public final RegistryIdentity child;
        public final LocalStudent local;
        public Binding(RegistryIdentity child, LocalStudent local) {
            this.child = Objects.requireNonNull(child);
            this.local = Objects.requireNonNull(local);
        }
    }

    public static Result plan(String activeFamilyId, RegistryIdentity child, LocalStudent selected,
            Collection<LocalStudent> currentStudents, Collection<Binding> existingBindings,
            boolean explicitlyConfirmed) {
        RegistryIdentity.requireId(activeFamilyId);
        Objects.requireNonNull(child);
        Objects.requireNonNull(selected);
        Objects.requireNonNull(currentStudents);
        Objects.requireNonNull(existingBindings);
        if (!activeFamilyId.equals(child.familyId)) return Result.STALE_OR_FOREIGN;
        long matches = 0;
        for (LocalStudent student : currentStudents) {
            if (student.profileId == selected.profileId) {
                if (!student.equals(selected)) return Result.STALE_OR_FOREIGN;
                matches++;
            }
        }
        if (matches != 1) return Result.STALE_OR_FOREIGN;
        boolean same = false;
        int relevant = 0;
        for (Binding binding : existingBindings) {
            if (binding.child.equals(child) || binding.local.profileId == selected.profileId) {
                relevant++;
                if (!binding.child.equals(child) || !binding.local.equals(selected)) {
                    return Result.CONFLICT;
                }
                same = true;
            }
        }
        if (relevant > 1) return Result.CONFLICT;
        if (same) return Result.ALREADY_MAPPED;
        return explicitlyConfirmed ? Result.READY : Result.CONFIRMATION_REQUIRED;
    }
}
