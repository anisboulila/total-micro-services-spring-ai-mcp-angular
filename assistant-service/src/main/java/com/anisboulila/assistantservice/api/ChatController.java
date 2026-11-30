package com.anisboulila.assistantservice.api;

import com.anisboulila.assistantservice.ChatProperties;
import com.anisboulila.assistantservice.ChatService;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/chat")
@Profile({"local", "test"})
public class ChatController {

    private final ChatService chatService;
    private final int maxMessageLength;

    public ChatController(ChatService chatService, ChatProperties chatProperties) {
        this.chatService = chatService;
        this.maxMessageLength = chatProperties.maxMessageLength();
    }

    @PostMapping
    public ChatResponse chat(@RequestBody(required = false) ChatRequest request) {
        if (request == null || request.message() == null || request.message().isBlank()
                || request.message().length() > maxMessageLength) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid chat message");
        }
        return new ChatResponse(chatService.chat(request.message()));
    }
}
