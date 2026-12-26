package com.arengineering.llmgateway.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record ChatRequest(
        String model,
        @NotEmpty @Valid List<Message> messages,
        Double temperature) {

    public record Message(@NotBlank String role, @NotBlank String content) {
    }
}
