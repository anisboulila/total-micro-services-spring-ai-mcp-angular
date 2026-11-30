package com.anisboulila.assistantservice;

public final class ChatProviderException extends RuntimeException {

    private final Kind kind;

    public ChatProviderException(Kind kind) {
        super("Chat provider request failed.");
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }

    public enum Kind {
        UNAVAILABLE,
        TIMEOUT
    }
}
