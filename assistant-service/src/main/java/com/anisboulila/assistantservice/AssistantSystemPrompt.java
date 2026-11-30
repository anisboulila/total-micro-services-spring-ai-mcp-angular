package com.anisboulila.assistantservice;

import org.springframework.ai.chat.messages.SystemMessage;

public final class AssistantSystemPrompt {

    public static final String VERSION = "v1";
    private static final String TEXT = "You are a helpful assistant. Respond clearly and concisely.";

    private AssistantSystemPrompt() {
    }

    public static SystemMessage asSystemMessage() {
        return new SystemMessage(TEXT);
    }
}
