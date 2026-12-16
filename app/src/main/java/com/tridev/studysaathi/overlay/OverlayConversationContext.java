package com.tridev.studysaathi.overlay;

import com.tridev.studysaathi.data.ai.ConversationContextBudget;

/** Retains local turns independently from the Free Worker request budget. */
final class OverlayConversationContext {
    private OverlayConversationContext() { }

    static String append(String previous, String question, String answer) {
        return ConversationContextBudget.append(previous, question, answer);
    }

    static String forRequest(String context, String question) {
        return ConversationContextBudget.forRequest(context, ConversationContextBudget.FLOATING_CHARACTERS, question);
    }

    static String lastQuestion(String context) {
        return ConversationContextBudget.lastQuestion(context);
    }
}
