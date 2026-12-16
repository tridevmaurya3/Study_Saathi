package com.tridev.studysaathi.data.learning;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class IndicBookSearchRegressionTest {
    @Test public void hindiMatrasDistinguishWords() {
        assertEquals(22, BookSemanticSearch.findRelevantPages("नील", Arrays.asList(
                new ExactBookPageCitationBuilder.PageReference(11, "नल", "नल"),
                new ExactBookPageCitationBuilder.PageReference(22, "नील", "नील")), 1)
                .get(0).getPageNumber());
    }

    @Test public void sanskritInflectionDoesNotMatchUnrelatedWord() {
        assertEquals(32, BookSemanticSearch.findRelevantPages("गुरुः", Arrays.asList(
                new ExactBookPageCitationBuilder.PageReference(31, "गर", "गर"),
                new ExactBookPageCitationBuilder.PageReference(32, "गुरुः", "गुरुः")), 1)
                .get(0).getPageNumber());
    }
}
