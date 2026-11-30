package com.anisboulila.assistantservice;

import com.anisboulila.assistantservice.api.ChatRequest;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.retry.autoconfigure.SpringAiRetryProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.ResourceAccessException;

import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = AssistantServiceApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AssistantServiceApplicationContextTest {

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private ChatClient chatClient;

    @Autowired
    private ChatService chatService;

    @Autowired
    private ChatProperties chatProperties;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private Environment environment;

    @Autowired
    private SpringAiRetryProperties retryProperties;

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
    void configuresHttpTimeoutsAndDisablesSpringAiRetries() {
        assertThat(environment.getProperty("spring.http.client.connect-timeout", Duration.class))
                .isEqualTo(Duration.ofSeconds(30));
        assertThat(environment.getProperty("spring.http.client.read-timeout", Duration.class))
                .isEqualTo(Duration.ofSeconds(30));
        assertThat(retryProperties.getMaxAttempts()).isEqualTo(1);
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

    @Test
    void returnsSanitizedUnavailableProblemWithoutRetrying() throws Exception {
        when(chatModel.call(any(Prompt.class)))
                .thenThrow(new ResourceAccessException(
                        "Could not connect to http://127.0.0.1:11434"));

        String body = mockMvc.perform(post("/api/v1/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Say hello\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("CHAT_PROVIDER_UNAVAILABLE"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(body).doesNotContain("127.0.0.1", "ResourceAccessException", "stackTrace");
        verify(chatModel, times(1)).call(any(Prompt.class));
    }

    @Test
    void returnsSanitizedTimeoutProblemWithoutRetrying() throws Exception {
        when(chatModel.call(any(Prompt.class)))
                .thenThrow(new ResourceAccessException(
                        "Read timed out for http://127.0.0.1:11434",
                        new SocketTimeoutException("Read timed out")));

        String body = mockMvc.perform(post("/api/v1/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Say hello\"}"))
                .andExpect(status().isGatewayTimeout())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("CHAT_TIMEOUT"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(body).doesNotContain("127.0.0.1", "SocketTimeoutException", "stackTrace");
        verify(chatModel, times(1)).call(any(Prompt.class));
    }

    @Test
    void returnsControlledProblemForAnUnusableModelResponse() throws Exception {
        when(chatModel.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of()));

        String body = mockMvc.perform(post("/api/v1/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Say hello\"}"))
                .andExpect(status().isBadGateway())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("CHAT_RESPONSE_INVALID"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(body).doesNotContain("ChatResponseException", "stackTrace");
        verify(chatModel, times(1)).call(any(Prompt.class));
    }

    @Test
    void serializesChatContractAndLoadsConfiguredMessageLimit() throws JsonProcessingException {
        ChatRequest request = new ChatRequest("Say hello");
        String requestJson = objectMapper.writeValueAsString(request);
        assertThat(requestJson).isEqualTo("{\"message\":\"Say hello\"}");
        assertThat(objectMapper.readValue(requestJson, ChatRequest.class)).isEqualTo(request);

        com.anisboulila.assistantservice.api.ChatResponse response =
                new com.anisboulila.assistantservice.api.ChatResponse("Hello");
        assertThat(objectMapper.writeValueAsString(response)).isEqualTo("{\"response\":\"Hello\"}");
        assertThat(chatProperties.maxMessageLength()).isEqualTo(1000);

        ChatRequest boundaryRequest = new ChatRequest("x".repeat(chatProperties.maxMessageLength()));
        String boundaryJson = objectMapper.writeValueAsString(boundaryRequest);
        assertThat(objectMapper.readValue(boundaryJson, ChatRequest.class).message())
                .hasSize(chatProperties.maxMessageLength());
    }

    @Test
    void localHttpEndpointReturnsTheMockedChatResponse() throws Exception {
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage("Hello")))));

        mockMvc.perform(post("/api/v1/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Say hello\"}"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.response").value("Hello"));

        verify(chatModel, times(1)).call(any(Prompt.class));
    }

    @Test
    void rejectsInvalidMessagesBeforeCallingTheModel() throws Exception {
        List<String> invalidBodies = List.of(
                "",
                "{}",
                "{\"message\":null}",
                "{\"message\":\"\"}",
                "{\"message\":\"   \"}",
                objectMapper.writeValueAsString(
                        new ChatRequest("x".repeat(chatProperties.maxMessageLength() + 1))));

        for (String body : invalidBodies) {
            mockMvc.perform(post("/api/v1/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }

        verify(chatModel, never()).call(any(Prompt.class));
    }
}
