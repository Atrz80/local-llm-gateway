package com.atrz80.llmgateway.model;

import jakarta.validation.constraints.NotBlank;

public record RagIngestRequest(@NotBlank String source, @NotBlank String text) {
}
