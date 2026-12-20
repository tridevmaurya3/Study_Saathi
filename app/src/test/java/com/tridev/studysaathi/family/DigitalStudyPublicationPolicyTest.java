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
        for(String invalid:List.of(""," ","..","o/other")){
            assertFalse(DigitalStudyPublicationPolicy.sameIdentity("p",invalid,"l","s","p",invalid,"l","s"));
            assertFalse(DigitalStudyPublicationPolicy.sameIdentity("p","o","l",invalid,"p","o","l",invalid));
        }
        assertTrue(DigitalStudyPublicationPolicy.sameIdentity("p","o","l","s","p","o","l","s"));
        assertFalse(DigitalStudyPublicationPolicy.sameIdentity("p","o","l","s","p","o","l","other"));
        assertFalse(DigitalStudyPublicationPolicy.sameIdentity("p","o","l","s","p","other","l","s"));
        assertFalse(DigitalStudyPublicationPolicy.sameIdentity("p","o","l","s","p","o","other","s"));
        assertFalse(DigitalStudyPublicationPolicy.sameIdentity("p","o","l","s","other","o","l","s"));
    }
    @Test public void existingQuizConsentNeverOptsIntoSmartExam(){
        assertEquals(List.of("quiz_results"),DigitalStudyPublicationPolicy.allowedScopes(ALL,List.of("quiz_results")));
        assertFalse(DigitalStudyPublicationPolicy.allowedScopes(ALL,ALL).contains(DigitalStudyPublicationPolicy.SMART_EXAM));
    }
    @Test public void smartConsentNeedsQuizGrantButDoesNotGrantQuizCapture(){
        List<String> smart=List.of(DigitalStudyPublicationPolicy.SMART_EXAM);
        assertEquals(smart,DigitalStudyPublicationPolicy.allowedScopes(ALL,smart));
        assertTrue(DigitalStudyPublicationPolicy.allowedScopes(List.of("curriculum"),smart).isEmpty());
        assertTrue(DigitalStudyPublicationPolicy.allowedScopes(smart,smart).isEmpty());
        assertEquals(List.of("quiz_results"),DigitalStudyPublicationPolicy.remoteScopes(smart));
        assertFalse(DigitalStudyPublicationPolicy.permits("quiz_attempts",smart,ALL));
        assertFalse(DigitalStudyPublicationPolicy.permits("smart_exam_results", smart, List.of("profile")));
        assertTrue(DigitalStudyPublicationPolicy.permits("smart_exam_results",smart,ALL));
    }
    @Test public void separateLocalSelectionsRetainCanonicalOrder(){
        List<String> both=List.of("quiz_results",DigitalStudyPublicationPolicy.SMART_EXAM);
        assertEquals(both,DigitalStudyPublicationPolicy.allowedScopes(ALL,both));
        assertEquals(List.of("quiz_results"),DigitalStudyPublicationPolicy.remoteScopes(both));
        assertTrue(DigitalStudyPublicationPolicy.permits("quiz_attempts",both,ALL));
        assertTrue(DigitalStudyPublicationPolicy.permits("smart_exam_results",both,ALL));
    }
    @Test public void smartOnlyRoomObservationDoesNotObserveQuizTable(){
        assertEquals(Set.of("student_profiles"),DigitalStudyExtendedObservation.tables(ALL,List.of(DigitalStudyPublicationPolicy.SMART_EXAM)));
    }
}
