package com.atrz80.llmgateway.model;

import jakarta.validation.constraints.NotBlank;

public record EmbeddingRequest(String model, @NotBlank String input) {
}
