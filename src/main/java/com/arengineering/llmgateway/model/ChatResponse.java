package com.arengineering.llmgateway.model;

public record ChatResponse(String model, String content, boolean cached) {
}
