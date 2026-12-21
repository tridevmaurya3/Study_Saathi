package com.tridev.studysaathi.registry;

import java.nio.charset.StandardCharsets;
import java.util.*;

/** Strict read-only wire contract. Parsing is not verification or permission. No storage or transport. */
public final class SecureDirectoryPreview {
    public static final String NOT_CONNECTED = "Secure directory not connected. Demo only; no real family data or access.";
    public enum Relationship { GUARDIAN, CHILD }
    public static final class Row {
        public final RegistryIdentity identity;
        public final String name;
        public final Relationship relationship;
        private Row(String family, String id, String name, Relationship relationship) {
            this.identity = new RegistryIdentity(family, id);
            this.name = name;
            this.relationship = relationship;
        }
    }
    public final List<Row> rows;
    private SecureDirectoryPreview(List<Row> rows) {
        this.rows = Collections.unmodifiableList(new ArrayList<>(rows));
    }
    public static SecureDirectoryPreview parse(Map<?,?> payload) {
        if (!fields(payload, "version","familyId","memberRole","rows","sharingGranted","profileMappingGranted")
                || !Integer.valueOf(1).equals(payload.get("version"))
                || !Boolean.FALSE.equals(payload.get("sharingGranted"))
                || !Boolean.FALSE.equals(payload.get("profileMappingGranted"))) throw invalid();
        String family = key(payload.get("familyId"));
        Object role = payload.get("memberRole");
        if (!"OWNER_ADMIN".equals(role) && !"GUARDIAN".equals(role)) throw invalid();
        Object list = payload.get("rows");
        if (!(list instanceof List)) throw invalid();
        List<?> items = (List<?>)list;
        if (items.size() < 2 || items.size() > 5) throw invalid();
        Set<String> seen = new HashSet<>();
        List<Row> rows = new ArrayList<>();
        int guardians = 0;
        for (Object item : items) {
            if (!(item instanceof Map)) throw invalid();
            Map<?,?> row = (Map<?,?>)item;
            if (!fields(row,"profileId","name","relationship")) throw invalid();
            String id = key(row.get("profileId"));
            if (!seen.add(id)) throw invalid();
            Object label = row.get("name");
            if (!(label instanceof String)) throw invalid();
            String name = (String)label;
            if (name.isEmpty() || name.length()>100 || !name.equals(name.trim()) || name.matches("(?s).*[\\x00-\\x1f\\x7f].*")) throw invalid();
            Relationship relationship;
            if ("GUARDIAN".equals(row.get("relationship"))) { relationship = Relationship.GUARDIAN; guardians++; }
            else if ("CHILD".equals(row.get("relationship"))) relationship = Relationship.CHILD;
            else throw invalid();
            rows.add(new Row(family,id,name,relationship));
        }
        if (guardians != 1) throw invalid();
        return new SecureDirectoryPreview(rows);
    }
    private static boolean fields(Map<?,?> map,String... names) {
        return map != null && map.keySet().equals(new HashSet<>(Arrays.asList(names)));
    }
    private static String key(Object value) {
        if (!(value instanceof String)) throw invalid();
        String s = (String)value;
        if (s.isEmpty() || !s.equals(s.trim()) || s.getBytes(StandardCharsets.UTF_8).length>128
            || s.matches("(?s).*[.#$\\[\\]/\\x00-\\x1f\\x7f].*")) throw invalid();
        return s;
    }
    private static IllegalArgumentException invalid() { return new IllegalArgumentException("INVALID_DIRECTORY_PREVIEW"); }
    public boolean grantsAccess() {return false;}
}
