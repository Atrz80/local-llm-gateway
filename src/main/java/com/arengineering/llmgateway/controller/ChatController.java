package com.arengineering.llmgateway.controller;

import com.arengineering.llmgateway.model.ChatRequest;
import com.arengineering.llmgateway.model.ChatResponse;
import com.arengineering.llmgateway.service.OllamaClient;
import com.arengineering.llmgateway.service.ResponseCache;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

@RestController
@RequestMapping("/api")
public class ChatController {

    private final OllamaClient ollama;
    private final ResponseCache cache;

    public ChatController(OllamaClient ollama, ResponseCache cache) {
        this.ollama = ollama;
        this.cache = cache;
    }

    @PostMapping("/chat")
    public Mono<ChatResponse> chat(@Valid @RequestBody ChatRequest request) {
        String model = ollama.resolveModel(request.model());
        String key = cacheKey(model, request);
        return cache.get(key)
                .map(content -> Mono.just(new ChatResponse(model, content, true)))
                .orElseGet(() -> ollama.chat(request)
                        .doOnNext(content -> cache.put(key, content))
                        .map(content -> new ChatResponse(model, content, false)));
    }

    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> chatStream(@Valid @RequestBody ChatRequest request) {
        return ollama.chatStream(request)
                .map(token -> ServerSentEvent.<String>builder().data(token).build());
    }

    private String cacheKey(String model, ChatRequest request) {
        StringBuilder raw = new StringBuilder(model);
        request.messages().forEach(m -> raw.append('|').append(m.role()).append(':').append(m.content()));
        raw.append('|').append(request.temperature());
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(raw.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            return raw.toString();
        }
    }
}
