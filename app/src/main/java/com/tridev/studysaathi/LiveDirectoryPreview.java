package com.tridev.studysaathi;

import java.util.*;
/** Strict isolated Phase 4G wire model. No storage or mapping. */
public final class LiveDirectoryPreview {
    public static final boolean LIVE_ENABLED = false;
    private static final Set<String> TOP = new HashSet<>(Arrays.asList("version","familyId","revision","rows","sharingGranted","profileMappingGranted"));
    private static final Set<String> ROW = new HashSet<>(Arrays.asList("profileId","name","relationship"));
    private static boolean key(Object v) {return v instanceof String && ((String)v).matches("[A-Za-z0-9_-]{1,128}");}
    public static List<Row> parse(Map<String,?> m,String expectedFamily,long expectedRevision) {
        if(m==null || !m.keySet().equals(TOP) || !Integer.valueOf(2).equals(m.get("version")) ||
          !key(expectedFamily) || !expectedFamily.equals(m.get("familyId")) || expectedRevision<1 ||
          !(m.get("revision") instanceof Number) || !Long.toString(expectedRevision).equals(m.get("revision").toString()) ||
          !Boolean.FALSE.equals(m.get("sharingGranted")) || !Boolean.FALSE.equals(m.get("profileMappingGranted")) ||
          !(m.get("rows") instanceof List)) throw new IllegalArgumentException("Directory unavailable");
        List<?> raw=(List<?>)m.get("rows"); if(raw.size()<2||raw.size()>5) throw new IllegalArgumentException("Directory unavailable");
        List<Row> rows=new ArrayList<>(); Set<String> seen=new HashSet<>();
        for(Object v:raw) {
            if(!(v instanceof Map)) throw new IllegalArgumentException("Directory unavailable");
            Map<?,?> r=(Map<?,?>)v; Object id=r.get("profileId"),n=r.get("name"),role=r.get("relationship");
            String required=rows.isEmpty()?"GUARDIAN":"CHILD";
            if(!r.keySet().equals(ROW)||!key(id)||!seen.add((String)id)||!(n instanceof String)||!required.equals(role)) throw new IllegalArgumentException("Directory unavailable");
            String name=(String)n;
            if(name.isEmpty()||name.length()>100||!name.equals(name.trim())||name.codePoints().anyMatch(c->c<32||c==127||(c>=0x202a&&c<=0x202e)||(c>=0x2066&&c<=0x2069))) throw new IllegalArgumentException("Directory unavailable");
            rows.add(new Row((String)id,name,required));
        }
        return Collections.unmodifiableList(rows);
    }
    public static final class Row {
        public final String profileId,name,role;
        private Row(String i,String n,String r){profileId=i;name=n;role=r;}
    }
    static Map<String,Object> fixture(){
        Map<String,Object> m=new HashMap<>();m.put("version",2);m.put("familyId","example-family");m.put("revision",1L);
        List<Map<String,String>> rows=new ArrayList<>();
        for(String[] e:new String[][]{{"g","Example guardian","GUARDIAN"},{"a","Example child A","CHILD"},{"c","Example child C","CHILD"}}){
            Map<String,String> r=new HashMap<>();r.put("profileId",e[0]);r.put("name",e[1]);r.put("relationship",e[2]);rows.add(r);
        }
        m.put("rows",rows);m.put("sharingGranted",false);m.put("profileMappingGranted",false);return m;
    }
}
