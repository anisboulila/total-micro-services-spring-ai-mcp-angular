package com.anisboulila.assistantservice.api;

import com.anisboulila.assistantservice.ChatProviderException;
import com.anisboulila.assistantservice.ChatResponseException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

@RestControllerAdvice
public class ChatErrorHandler {

    @ExceptionHandler(ChatProviderException.class)
    public ResponseEntity<ProblemDetail> handleProviderFailure(
            ChatProviderException exception,
            HttpServletRequest request) {
        if (exception.kind() == ChatProviderException.Kind.TIMEOUT) {
            return problem(
                    HttpStatus.GATEWAY_TIMEOUT,
                    "CHAT_TIMEOUT",
                    "Gateway Timeout",
                    "The chat model did not respond within the configured timeout.",
                    request);
        }
        return problem(
                HttpStatus.SERVICE_UNAVAILABLE,
                "CHAT_PROVIDER_UNAVAILABLE",
                "Service Unavailable",
                "The chat model is currently unavailable.",
                request);
    }

    @ExceptionHandler(ChatResponseException.class)
    public ResponseEntity<ProblemDetail> handleUnusableResponse(HttpServletRequest request) {
        return problem(
                HttpStatus.BAD_GATEWAY,
                "CHAT_RESPONSE_INVALID",
                "Bad Gateway",
                "The chat model returned no usable text.",
                request);
    }

    private static ResponseEntity<ProblemDetail> problem(
            HttpStatus status,
            String code,
            String title,
            String detail,
            HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("about:blank"));
        problem.setTitle(title);
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", code);

        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }
}
