package com.atrz80.llmgateway.model;

import jakarta.validation.constraints.NotBlank;

public record RagQueryRequest(String model, @NotBlank String question, Integer topK) {
}
