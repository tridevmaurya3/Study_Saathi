package com.tridev.studysaathi.family;
import org.junit.Test;
import static org.junit.Assert.*;
public class DigitalStudyReleaseFixtureTest{
    @Test public void rejectsRealFieldsAndSeparatesNamespace(){
        java.util.Map<String,Object> r=DigitalStudyReleaseFixture.row("student_profiles");
        assertTrue(DigitalStudyReleaseFixture.matches("student_profiles",r));
        r.put("student_name","Real Name");assertFalse(DigitalStudyReleaseFixture.matches("student_profiles",r));
        assertFalse(DigitalStudyReleaseFixture.matches("quiz_attempts",r));
        assertNotEquals(DigitalStudyReleaseFixture.namespace("p","u",false),DigitalStudyReleaseFixture.namespace("p","u",true));
    }
}
