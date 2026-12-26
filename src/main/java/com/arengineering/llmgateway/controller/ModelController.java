package com.arengineering.llmgateway.controller;

import com.arengineering.llmgateway.service.OllamaClient;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class ModelController {

    private final OllamaClient ollama;

    public ModelController(OllamaClient ollama) {
        this.ollama = ollama;
    }

    @GetMapping("/models")
    public Mono<JsonNode> models() {
        return ollama.listModels();
    }

    @GetMapping("/health")
    public Mono<Map<String, Object>> health() {
        return ollama.isUp().map(up -> Map.of(
                "gateway", "up",
                "ollama", up ? "up" : "down"));
    }
}
