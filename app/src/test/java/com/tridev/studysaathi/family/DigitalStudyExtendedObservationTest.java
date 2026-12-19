package com.tridev.studysaathi.family;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static org.junit.Assert.*;

public class DigitalStudyExtendedObservationTest {
    private final List<String> all=Arrays.asList("profile","progress","curriculum","digital_content","quiz_results");
    @Test public void oldPilotCannotObserveExtendedTables(){
        assertTrue(DigitalStudyExtendedObservation.tables(all,Arrays.asList("profile","progress")).isEmpty());
        assertFalse(DigitalStudyExtendedObservation.relevant(all,Collections.emptyList(),Collections.singleton("school_books")));
    }
    @Test public void contentRequiresCurriculumAndExplicitConsent(){
        assertTrue(DigitalStudyExtendedObservation.tables(all,Collections.singletonList("digital_content")).isEmpty());
        assertEquals(7,DigitalStudyExtendedObservation.tables(all,Arrays.asList("curriculum","digital_content")).size());
        assertFalse(DigitalStudyExtendedObservation.relevant(all,Collections.singletonList("curriculum"),Collections.singleton("school_book_chapter_pages")));
        assertTrue(DigitalStudyExtendedObservation.relevant(all,Arrays.asList("curriculum","digital_content"),Collections.singleton("school_book_chapter_pages")));
    }
    @Test public void quizScopeDoesNotObserveAnswersOrSmartExamPreferences(){
        assertEquals(2,DigitalStudyExtendedObservation.tables(all,Collections.singletonList("quiz_results")).size());
        assertTrue(DigitalStudyExtendedObservation.relevant(all,Collections.singletonList("quiz_results"),Collections.singleton("quiz_attempts")));
        assertFalse(DigitalStudyExtendedObservation.relevant(all,Collections.singletonList("quiz_results"),Collections.singleton("smart_exam_results")));
        assertFalse(DigitalStudyExtendedObservation.relevant(Collections.singletonList("profile"),all,Collections.singleton("quiz_attempts")));
    }
}
