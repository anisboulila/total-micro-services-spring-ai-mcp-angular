package com.anisboulila.assistantservice;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@SpringBootTest(classes = AssistantServiceApplication.class)
@ActiveProfiles("test")
class AssistantServiceApplicationContextTest {

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private ChatClient chatClient;

    @MockitoBean
    private ChatModel chatModel;

    @Test
    void loadsChatModelDoubleWithoutCallingTheProvider() {
        assertThat(applicationContext.getBeansOfType(ChatModel.class))
                .hasSize(1)
                .containsValue(chatModel);
        verify(chatModel, never()).call(any(Prompt.class));
    }

    @Test
    void providesChatClientBuiltFromTheConfiguredModel() {
        assertThat(applicationContext.getBeansOfType(ChatClient.class))
                .hasSize(1)
                .containsValue(chatClient);
        assertThat(chatClient).isNotSameAs(chatModel);
        verify(chatModel, never()).call(any(Prompt.class));
    }
}
