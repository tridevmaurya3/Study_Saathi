package com.tridev.studysaathi.registry;

import java.util.Objects;

/** Versioned registry identity. No authentication, network or persistence side effects. */
public final class RegistryIdentity {
    public static final int VERSION = 1;
    public final String familyId;
    public final String profileId;

    public RegistryIdentity(String familyId, String profileId) {
        this.familyId = requireId(familyId);
        this.profileId = requireId(profileId);
    }

    public static String requireId(String id) {
        if (id == null || id.trim().isEmpty() || !id.equals(id.trim())
                || id.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 768) {
            throw new IllegalArgumentException("Invalid registry ID");
        }
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            if (c < 32 || c == 127 || ".#$[]/".indexOf(c) >= 0) {
                throw new IllegalArgumentException("Invalid registry ID");
            }
        }
        return id;
    }

    @Override public boolean equals(Object value) {
        if (!(value instanceof RegistryIdentity)) return false;
        RegistryIdentity other = (RegistryIdentity) value;
        return familyId.equals(other.familyId) && profileId.equals(other.profileId);
    }

    @Override public int hashCode() { return Objects.hash(familyId, profileId); }
}
