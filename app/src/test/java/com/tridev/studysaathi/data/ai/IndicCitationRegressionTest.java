package com.tridev.studysaathi.data.ai;

import org.junit.Test;
import static org.junit.Assert.*;

public class IndicCitationRegressionTest {
    private static final String REF = "[[VERIFIED_BOOK_PAGE page=12]]\nपाठ\n[[END_VERIFIED_BOOK_PAGE]]";

    @Test public void hindiDevanagariDigitsRecognized() {
        assertTrue(BookAnswerGroundingValidator.validate("पृष्ठ १२", REF).isGrounded());
    }

    @Test public void inventedSanskritPageRejected() {
        assertTrue(BookAnswerGroundingValidator.validate("पृष्ठे १९", REF).hasUnsupportedCitation());
    }

    @Test public void inventedRangeEndRejected() {
        assertTrue(BookAnswerGroundingValidator.validate("पृष्ठ १२–१९", REF).hasUnsupportedCitation());
    }
}
