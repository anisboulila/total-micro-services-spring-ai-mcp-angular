package com.anisboulila.assistantservice;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(classes = AssistantServiceApplication.class)
@ActiveProfiles("test")
class AssistantServiceApplicationContextTest {

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private ChatClient chatClient;

    @Autowired
    private ChatService chatService;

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

    @Test
    void sendsSystemAndUserMessagesOnceAndReturnsTheModelText() {
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage("Hello")))));

        assertThat(chatService.chat("Say hello")).isEqualTo("Hello");

        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(1)).call(promptCaptor.capture());
        Prompt prompt = promptCaptor.getValue();
        assertThat(prompt.getInstructions()).hasSize(2);
        assertThat(prompt.getSystemMessage().getText())
                .isEqualTo(AssistantSystemPrompt.asSystemMessage().getText());
        assertThat(prompt.getUserMessage().getText()).isEqualTo("Say hello");
    }

    @Test
    void rejectsBlankModelTextWithoutInventingAResponse() {
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage("  ")))));

        assertThatThrownBy(() -> chatService.chat("Say hello"))
                .isInstanceOf(ChatResponseException.class)
                .hasMessage("Chat model returned no usable text.");

        verify(chatModel, times(1)).call(any(Prompt.class));
    }

    @Test
    void rejectsModelResponseWithoutAGeneration() {
        when(chatModel.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of()));

        assertThatThrownBy(() -> chatService.chat("Say hello"))
                .isInstanceOf(ChatResponseException.class)
                .hasMessage("Chat model returned no usable text.");

        verify(chatModel, times(1)).call(any(Prompt.class));
    }
}
