package com.tridev.studysaathi.registry;
import org.junit.Test;
import static org.junit.Assert.*;
public class EducationMappingPreviewTest {
    @Test public void onlyFictionalRows(){
        int guardians=0,children=0;
        for(EducationMappingPreview.Row r:EducationMappingPreview.rows()){
            assertEquals("demo-family",r.identity.familyId);assertTrue(r.label.startsWith("Demo "));
            if(r.role==EducationMappingPreview.Role.GUARDIAN)guardians++;else children++;
        }
        assertEquals(2,guardians);assertEquals(2,children);
    }
    @Test public void immutableRows(){try{EducationMappingPreview.rows().clear();fail();}catch(UnsupportedOperationException expected){}}
    @Test public void allOptionsNoGrant(){for(EducationMappingPreview.Choice c:EducationMappingPreview.Choice.values()){
        assertFalse(EducationMappingPreview.review(c).isEmpty());assertFalse(EducationMappingPreview.grantsAccess());}}
}
