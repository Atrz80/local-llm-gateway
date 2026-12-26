package com.arengineering.llmgateway.service;

import com.arengineering.llmgateway.config.GatewayProperties;
import com.arengineering.llmgateway.model.ChatRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

/**
 * Thin reactive client for the Ollama HTTP API.
 * Docs: https://github.com/ollama/ollama/blob/main/docs/api.md
 */
@Service
public class OllamaClient {

    private final WebClient webClient;
    private final GatewayProperties properties;
    private final ObjectMapper objectMapper;
    private final java.util.concurrent.atomic.AtomicInteger inFlight = new java.util.concurrent.atomic.AtomicInteger();

    public OllamaClient(WebClient ollamaWebClient, GatewayProperties properties, ObjectMapper objectMapper) {
        this.webClient = ollamaWebClient;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public String resolveModel(String requested) {
        return (requested == null || requested.isBlank())
                ? properties.ollama().defaultModel()
                : requested;
    }

    /** One-shot completion for agents: small context, capped reply, model kept warm. */
    public Mono<String> complete(String model, String system, String user, int maxTokens) {
        ChatRequest request = new ChatRequest(model, List.of(
                new ChatRequest.Message("system", system),
                new ChatRequest.Message("user", user)), 0.2);
        return chat(request, maxTokens);
    }

    public Mono<String> chat(ChatRequest request) { return chat(request, 0); }

    private Mono<String> chat(ChatRequest request, int maxTokens) {
        if (inFlight.incrementAndGet() > properties.ollama().maxConcurrency()) {
            inFlight.decrementAndGet();
            return Mono.error(new IllegalStateException("LLM busy: concurrency limit reached, retry shortly"));
        }
        String model = resolveModel(request.model());
        return webClient.post()
                .uri("/api/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(chatPayload(model, request, false, maxTokens))
                .retrieve()
                .bodyToMono(JsonNode.class)
                .map(json -> json.path("message").path("content").asText(""))
                .doFinally(signal -> inFlight.decrementAndGet());
    }

    /** Streams assistant tokens as they arrive from Ollama (NDJSON in, plain text out). */
    public Flux<String> chatStream(ChatRequest request) {
        String model = resolveModel(request.model());
        return webClient.post()
                .uri("/api/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_NDJSON)
                .bodyValue(chatPayload(model, request, true, 0))
                .retrieve()
                .bodyToFlux(String.class)
                .map(this::extractToken)
                .filter(token -> !token.isEmpty());
    }

    public Mono<List<Double>> embed(String model, String input) {
        String resolved = (model == null || model.isBlank())
                ? properties.ollama().embeddingModel()
                : model;
        return webClient.post()
                .uri("/api/embed")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("model", resolved, "input", input))
                .retrieve()
                .bodyToMono(JsonNode.class)
                .map(json -> {
                    JsonNode vector = json.path("embeddings").path(0);
                    List<Double> result = new java.util.ArrayList<>(vector.size());
                    vector.forEach(value -> result.add(value.asDouble()));
                    return result;
                });
    }

    public Mono<JsonNode> listModels() {
        return webClient.get()
                .uri("/api/tags")
                .retrieve()
                .bodyToMono(JsonNode.class);
    }

    public Mono<Boolean> isUp() {
        return webClient.get()
                .uri("/")
                .retrieve()
                .toBodilessEntity()
                .map(response -> response.getStatusCode().is2xxSuccessful())
                .onErrorReturn(false);
    }

    private Map<String, Object> chatPayload(String model, ChatRequest request, boolean stream, int maxTokens) {
        Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("model", model);
        payload.put("stream", stream);
        payload.put("messages", request.messages().stream()
                .map(m -> Map.of("role", m.role(), "content", m.content()))
                .toList());
        payload.put("keep_alive", properties.ollama().keepAlive());
        Map<String, Object> options = new java.util.HashMap<>();
        options.put("num_ctx", properties.ollama().numCtx());
        if (request.temperature() != null) options.put("temperature", request.temperature());
        if (maxTokens > 0) options.put("num_predict", maxTokens);
        payload.put("options", options);
        return payload;
    }

    private String extractToken(String ndjsonLine) {
        try {
            JsonNode json = objectMapper.readTree(ndjsonLine);
            return json.path("message").path("content").asText("");
        } catch (Exception e) {
            return "";
        }
    }
}
