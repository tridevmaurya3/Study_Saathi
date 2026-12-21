package com.tridev.studysaathi.registry;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.tridev.studysaathi.registry.StudentMappingPlanner.Result.*;
public class StudentMappingFixtureTest{
    @Test public void existingIdStableAndPersistence(){
        StudentMappingFixture f=new StudentMappingFixture();assertEquals(CONFIRMATION_REQUIRED,f.review("child-A",1,false));
        f.save("child-A",1,true);StudentMappingFixture restored=StudentMappingFixture.decode(f.encode());
        assertEquals(Long.valueOf(1),restored.mapped("child-A"));assertEquals(ALREADY_MAPPED,restored.review("child-A",1,true));assertEquals(CONFLICT,restored.review("child-B",1,true));
    }
    @Test public void newFixtureOnlyAndUnlinkIndependent(){
        StudentMappingFixture f=new StudentMappingFixture();f.save("child-A",f.newId("child-A"),true);f.save("child-B",2,true);f.unlink("child-A");
        StudentMappingFixture restored=StudentMappingFixture.decode(f.encode());assertNull(restored.mapped("child-A"));assertEquals(Long.valueOf(2),restored.mapped("child-B"));assertEquals(STALE_OR_FOREIGN,restored.review("child-B",101,true));
    }
    @Test public void cannotSaveWithoutConfirmationOrForeignStudent(){
        StudentMappingFixture f=new StudentMappingFixture();
        for(long id:new long[]{1,999}){try{f.save("child-A",id,false);fail("Expected denial");}catch(IllegalArgumentException expected){}}
        assertEquals(STALE_OR_FOREIGN,f.review("other",1,true));assertNull(f.mapped("child-A"));
    }
    @Test public void malformedDuplicateAndUnsafeFixturesRejected(){
        for(String s:new String[]{"invalid","mapping-fixture-v1\nchild-A,1\nchild-B,1\n","mapping-fixture-v1\nchild-A,1\nchild-A,2\n","mapping-fixture-v1\nchild-A,99\n"}){
            try{StudentMappingFixture.decode(s);fail("Expected denial");}catch(IllegalArgumentException expected){}
        }
    }
}
