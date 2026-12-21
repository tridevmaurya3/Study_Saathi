package com.tridev.studysaathi.registry;

import java.util.*;

/** Phase 4A only: fixed fictional directory, no real remote rows, auth or persistence. */
public final class EducationMappingPreview {
    private EducationMappingPreview(){}
    public enum Role { GUARDIAN, CHILD }
    public static final class Row {
        public final RegistryIdentity identity;
        public final String label;
        public final Role role;
        private Row(String id,String label,Role role){
            this.identity=new RegistryIdentity("demo-family",id);this.label=label;this.role=role;
        }
    }
    private static final List<Row> ROWS=Collections.unmodifiableList(Arrays.asList(
        new Row("demo-father","Demo Father",Role.GUARDIAN),
        new Row("demo-mother","Demo Mother",Role.GUARDIAN),
        new Row("demo-child-a","Demo Child A",Role.CHILD),
        new Row("demo-child-b","Demo Child B",Role.CHILD)));
    public static List<Row> rows(){return ROWS;}
    public enum Choice { EXISTING, NEW, SKIP }
    public static String review(Choice choice){
        switch(Objects.requireNonNull(choice)){
            case EXISTING:return "Would review an existing student without changing its ID or records.";
            case NEW:return "Would open student setup for school, class, board and medium.";
            default:return "Would leave this child unmapped.";
        }
    }
    public static boolean grantsAccess(){return false;}
}
