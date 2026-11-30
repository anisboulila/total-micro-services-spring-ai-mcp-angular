package com.anisboulila.assistantservice;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Service;

@Service
public class ChatService {

    private final ChatClient chatClient;

    public ChatService(ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    public String chat(String message) {
        ChatResponse response = chatClient.prompt()
                .system(AssistantSystemPrompt.asSystemMessage().getText())
                .user(message)
                .call()
                .chatResponse();
        if (response == null || response.getResult() == null) {
            throw new ChatResponseException();
        }

        AssistantMessage output = response.getResult().getOutput();
        String text = output == null ? null : output.getText();
        if (text == null || text.isBlank()) {
            throw new ChatResponseException();
        }
        return text;
    }
}
