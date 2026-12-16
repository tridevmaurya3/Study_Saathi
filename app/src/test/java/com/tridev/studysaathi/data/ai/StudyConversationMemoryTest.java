package com.tridev.studysaathi.data.ai;

import org.junit.Test;
import static org.junit.Assert.*;

public class StudyConversationMemoryTest {
    @Test public void newestTurnNotLostWhenEarlierAnswerFillsBudget() {
        StudyConversationMemory memory = new StudyConversationMemory();
        StringBuilder longAnswer = new StringBuilder();
        for (int i = 0; i < 400; i++) longAnswer.append("प्रकाश संश्लेषण ");
        for (int i = 1; i <= 5; i++) memory.addTurn("Q" + i, longAnswer.toString());
        assertTrue(memory.buildContextForNextQuestion().contains("Q5"));
        assertTrue(memory.buildContextForNextQuestion().length() <= 8000);
    }

    @Test public void clearRemovesPreviousStudentContext() {
        StudyConversationMemory memory = new StudyConversationMemory();
        memory.addTurn("PRIVATE_A", "ANSWER_A");
        memory.clear();
        assertEquals("", memory.buildContextForNextQuestion());
    }

    @Test public void regenerateReplacesPreviousAnswer() {
        StudyConversationMemory memory = new StudyConversationMemory();
        memory.addTurn("प्रश्न", "गलत");
        memory.replaceLastAnswer("प्रश्न", "सही");
        assertEquals(1, memory.getTurnCount());
        assertEquals("सही", memory.getLastAnswer());
    }
}
