package com.tridev.studysaathi.registry;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class SecureDirectoryPreviewTest {
    private Map<String,Object> row(String id,String role) {
        Map<String,Object> r=new HashMap<>();r.put("profileId",id);r.put("name","Demo");r.put("relationship",role);return r;
    }
    private Map<String,Object> payload() {
        Map<String,Object> p=new HashMap<>();
        p.put("version",1);p.put("familyId","family-1");p.put("memberRole","GUARDIAN");
        p.put("rows",Arrays.asList(row("g1","GUARDIAN"),row("c1","CHILD")));
        p.put("sharingGranted",false);p.put("profileMappingGranted",false);return p;
    }
    private void reject(Map<String,Object> p) {
        try {SecureDirectoryPreview.parse(p);fail("accepted invalid payload");}
        catch(IllegalArgumentException expected){assertEquals("INVALID_DIRECTORY_PREVIEW",expected.getMessage());}
    }
    @Test public void validPreviewNeverGrantsAccess() {
        SecureDirectoryPreview p=SecureDirectoryPreview.parse(payload());
        assertEquals(2,p.rows.size());assertFalse(p.grantsAccess());
    }
    @Test public void rejectPermissionsOrExtraFields() {
        for(String k:Arrays.asList("sharingGranted","profileMappingGranted","memberRole","version","extra")){
            Map<String,Object> p=payload();p.put(k,true);reject(p);
        }
    }
    @Test public void rejectDuplicateOrWrongRoles() {
        for(List<?> rows:Arrays.asList(Arrays.asList(row("g1","GUARDIAN"),row("g1","CHILD")),
            Arrays.asList(row("g1","GUARDIAN"),row("g2","GUARDIAN")),
            Arrays.asList(row("g1","GUARDIAN"),row("c1","ADULT")))){
            Map<String,Object> p=payload();p.put("rows",rows);reject(p);
        }
    }
    @Test public void rejectPrivateFieldsAndForeignPath() {
        Map<String,Object> p=payload(), r=row("c1","CHILD");r.put("email","demo@example.test");
        p.put("rows",Arrays.asList(row("g1","GUARDIAN"),r));reject(p);
        p=payload();p.put("familyId","foreign/family");reject(p);
    }
    @Test public void rejectUnboundedOrEmptyDirectory() {
        Map<String,Object> p=payload();p.put("rows",Collections.emptyList());reject(p);
        p=payload();p.put("rows",Arrays.asList(row("g1","GUARDIAN"),row("c1","CHILD"),row("c2","CHILD"),row("c3","CHILD"),row("c4","CHILD"),row("c5","CHILD")));reject(p);
    }
}
