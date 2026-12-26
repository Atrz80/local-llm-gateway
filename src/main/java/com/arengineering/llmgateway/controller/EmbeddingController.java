package com.arengineering.llmgateway.controller;

import com.arengineering.llmgateway.config.GatewayProperties;
import com.arengineering.llmgateway.model.EmbeddingRequest;
import com.arengineering.llmgateway.model.EmbeddingResponse;
import com.arengineering.llmgateway.service.OllamaClient;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api")
public class EmbeddingController {

    private final OllamaClient ollama;
    private final GatewayProperties properties;

    public EmbeddingController(OllamaClient ollama, GatewayProperties properties) {
        this.ollama = ollama;
        this.properties = properties;
    }

    @PostMapping("/embeddings")
    public Mono<EmbeddingResponse> embeddings(@Valid @RequestBody EmbeddingRequest request) {
        String model = (request.model() == null || request.model().isBlank())
                ? properties.ollama().embeddingModel()
                : request.model();
        return ollama.embed(model, request.input())
                .map(vector -> new EmbeddingResponse(model, vector));
    }
}
