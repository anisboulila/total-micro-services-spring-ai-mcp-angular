package com.anisboulila.assistantservice;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "assistant.chat")
public record ChatProperties(int maxMessageLength) {
}
