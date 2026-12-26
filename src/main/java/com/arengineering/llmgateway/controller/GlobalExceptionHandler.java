package com.arengineering.llmgateway.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(WebExchangeBindException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Map<String, Object> validation(WebExchangeBindException ex) {
        return Map.of("error", "validation failed", "detail", ex.getReason());
    }

    @ExceptionHandler(WebClientRequestException.class)
    @ResponseStatus(HttpStatus.BAD_GATEWAY)
    Map<String, Object> ollamaUnreachable(WebClientRequestException ex) {
        return Map.of("error", "Ollama is not reachable",
                "detail", "Is Ollama running? Try: ollama serve");
    }

    @ExceptionHandler(WebClientResponseException.class)
    @ResponseStatus(HttpStatus.BAD_GATEWAY)
    Map<String, Object> ollamaError(WebClientResponseException ex) {
        return Map.of("error", "Ollama returned an error",
                "status", ex.getStatusCode().value(),
                "detail", ex.getResponseBodyAsString());
    }
}
