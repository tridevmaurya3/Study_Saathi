package com.tridev.studysaathi.data.ai;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class SmartCompanionContextTest {
    @Test public void differentProfilesSubjectsAndChaptersHaveDistinctStorageScopes() {
        String a = ConversationScopeKey.of(1, 10, "हिंदी", 21, "पाठ");
        assertNotEquals(a, ConversationScopeKey.of(2, 10, "हिंदी", 21, "पाठ"));
        assertNotEquals(a, ConversationScopeKey.of(1, 11, "संस्कृत", 21, "पाठ"));
        assertNotEquals(a, ConversationScopeKey.of(1, 10, "हिंदी", 22, "पाठ"));
        assertEquals(a, ConversationScopeKey.of(1, 10, "हिंदी", 21, "पाठ"));
    }

    @Test public void ambiguousDelimitersDoNotCollide() {
        assertNotEquals(ConversationScopeKey.of(1, 0, "a:b", 0, "c"),
                ConversationScopeKey.of(1, 0, "a", 0, "b:c"));
    }

    @Test public void twentyFourLongTurnsKeepLatestQuestionAndCompleteLabels() {
        List<SmartCompanionConversationStore.Turn> turns = new ArrayList<>();
        StringBuilder answer = new StringBuilder();
        for (int i = 0; i < 1000; i++) answer.append("संस्कृतम् 😀 ");
        for (int i = 1; i <= 24; i++)
            turns.add(new SmartCompanionConversationStore.Turn("प्रश्न " + i, answer.toString(), "test", true, i));
        String result = SmartCompanionConversationStore.buildConversationContext(turns);
        assertTrue(result.startsWith("Student: "));
        assertTrue(result.contains("Student: प्रश्न 24\nTutor: "));
        assertTrue(result.length() <= 8000);
    }

    @Test public void floatingRequestKeepsLatestEvenAfterThirtyTurnsWithinWorkerBudget() {
        String history = "";
        StringBuilder question = new StringBuilder();
        StringBuilder answer = new StringBuilder();
        for (int i = 0; i < 1000; i++) { question.append("क "); answer.append("गुरुः 😀 "); }
        for (int i = 1; i <= 30; i++)
            history = ConversationContextBudget.append(history, "Q" + i + " " + question, answer.toString());
        String request = ConversationContextBudget.forRequest(history, 3600);
        assertTrue(request.contains("Student: Q30 "));
        assertTrue(request.contains("Student: Q29 "));
        assertFalse(request.contains("Student: Q1 "));
        assertTrue(request.length() <= 3600);
        assertFalse(hasUnpairedSurrogate(request));
    }

    @Test public void olderRelevantQuestionIsRetrievedWithoutIncreasingWorkerBudget() {
        String history = ConversationContextBudget.append("", "चुंबकीय क्षेत्र", "संग्रहीत तथ्य");
        for (int i = 0; i < 18; i++)
            history = ConversationContextBudget.append(history, "अन्य पाठ " + i, "सामान्य उत्तर");
        String request = ConversationContextBudget.forRequest(history, 3600, "चुंबकीय क्षेत्र वाला प्रश्न");
        assertTrue(request.contains("संग्रहीत तथ्य"));
        assertTrue(request.contains("अन्य पाठ 17"));
        assertTrue(request.length() <= 3600);
    }

    private boolean hasUnpairedSurrogate(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isHighSurrogate(c)) {
                if (i + 1 == text.length() || !Character.isLowSurrogate(text.charAt(++i))) return true;
            } else if (Character.isLowSurrogate(c)) return true;
        }
        return false;
    }
}
