package com.atrz80.llmgateway.model;

public record ChatResponse(String model, String content, boolean cached) {
}
