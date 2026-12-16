package com.tridev.studysaathi.overlay;

import org.junit.Test;
import static org.junit.Assert.*;

public class OverlayConversationContextTest {
    @Test public void sixShortHindiTurnsRemainAvailable() {
        String memory = "";
        for (int i = 1; i <= 6; i++) {
            memory = OverlayConversationContext.append(memory, "प्रश्न " + i, "उत्तर " + i);
        }
        assertTrue(memory.contains("प्रश्न 1"));
        assertEquals("प्रश्न 6", OverlayConversationContext.lastQuestion(memory));
    }

    @Test public void retainsLatestQuestionAfterLongAnswers() {
        String memory = "";
        for (int i = 0; i < 10; i++) {
            memory = OverlayConversationContext.append(memory, "प्रश्न " + i, repeat("संस्कृतम् ", 300));
        }
        assertEquals("प्रश्न 9", OverlayConversationContext.lastQuestion(memory));
        assertTrue(memory.contains("प्रश्न 8"));
    }

    private static String repeat(String text, int n) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < n; i++) result.append(text);
        return result.toString();
    }
}
