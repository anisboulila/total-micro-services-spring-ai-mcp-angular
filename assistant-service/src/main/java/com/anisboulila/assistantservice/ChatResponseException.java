package com.anisboulila.assistantservice;

public final class ChatResponseException extends RuntimeException {

    public ChatResponseException() {
        super("Chat model returned no usable text.");
    }
}
