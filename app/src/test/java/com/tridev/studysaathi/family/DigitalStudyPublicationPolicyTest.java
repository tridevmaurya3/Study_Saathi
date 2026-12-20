package com.tridev.studysaathi.family;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class DigitalStudyPublicationPolicyTest {
    private static final List<String> ALL=Arrays.asList("profile","progress","curriculum","digital_content","quiz_results");
    @Test public void networkGateIsClosed(){assertFalse(DigitalStudyPublicationPolicy.enabled());}
    @Test public void scopeRequiresExplicitConsentAndServerGrant(){
        assertTrue(DigitalStudyPublicationPolicy.permits("school_books",List.of("curriculum"),ALL));
        assertFalse(DigitalStudyPublicationPolicy.permits("school_books",List.of("curriculum"),List.of("digital_content")));
        assertFalse(DigitalStudyPublicationPolicy.permits("school_books",List.of("profile"),ALL));
    }
    @Test public void digitalContentRequiresParentScopeOnBothSides(){
        assertFalse(DigitalStudyPublicationPolicy.permits("school_book_chapter_pages",List.of("digital_content"),ALL));
        assertFalse(DigitalStudyPublicationPolicy.permits("school_book_chapter_pages",ALL,List.of("digital_content")));
        assertTrue(DigitalStudyPublicationPolicy.permits("school_book_chapter_pages",List.of("curriculum","digital_content"),ALL));
    }
    @Test public void pilotAndUnboundSmartExamCannotLeakIntoExtendedDrain(){
        for(String table:List.of("student_profiles","lesson_progress","smart_exam_results","unknown"))
            assertFalse(DigitalStudyPublicationPolicy.permits(table,ALL,ALL));
        assertTrue(DigitalStudyPublicationPolicy.permits("quiz_attempts",List.of("quiz_results"),ALL));
    }
    @Test public void crossAccountOrStudentNeverMatches(){
        assertTrue(DigitalStudyPublicationPolicy.sameIdentity("p","o","l","s","p","o","l","s"));
        assertFalse(DigitalStudyPublicationPolicy.sameIdentity("p","o","l","s","p","o","l","other"));
        assertFalse(DigitalStudyPublicationPolicy.sameIdentity("p","o","l","s","p","other","l","s"));
        assertFalse(DigitalStudyPublicationPolicy.sameIdentity("p","o","l","s","p","o","other","s"));
        assertFalse(DigitalStudyPublicationPolicy.sameIdentity("p","o","l","s","other","o","l","s"));
    }
}
