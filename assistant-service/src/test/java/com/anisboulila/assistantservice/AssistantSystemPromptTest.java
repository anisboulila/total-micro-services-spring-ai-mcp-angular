package com.anisboulila.assistantservice;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AssistantSystemPromptTest {

    @Test
    void createsAVersionedSystemMessage() {
        assertThat(AssistantSystemPrompt.VERSION).isEqualTo("v1");
        assertThat(AssistantSystemPrompt.asSystemMessage().getText())
                .isEqualTo("You are a helpful assistant. Respond clearly and concisely.");
    }
}
