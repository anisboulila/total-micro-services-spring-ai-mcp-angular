package com.anisboulila.assistantservice;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.concurrent.TimeoutException;

@Service
public class ChatService {

    private final ChatClient chatClient;

    public ChatService(ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    public String chat(String message) {
        ChatResponse response;
        try {
            response = chatClient.prompt()
                    .system(AssistantSystemPrompt.asSystemMessage().getText())
                    .user(message)
                    .call()
                    .chatResponse();
        } catch (ResourceAccessException | TransientAiException | NonTransientAiException exception) {
            ChatProviderException.Kind kind = hasTimeoutCause(exception)
                    ? ChatProviderException.Kind.TIMEOUT
                    : ChatProviderException.Kind.UNAVAILABLE;
            throw new ChatProviderException(kind);
        }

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

    private static boolean hasTimeoutCause(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof SocketTimeoutException
                    || cause instanceof HttpTimeoutException
                    || cause instanceof TimeoutException) {
                return true;
            }
            if (cause == cause.getCause()) {
                break;
            }
        }
        return false;
    }
}
