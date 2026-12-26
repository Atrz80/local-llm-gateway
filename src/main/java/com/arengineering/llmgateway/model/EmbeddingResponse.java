package com.arengineering.llmgateway.model;

import java.util.List;

public record EmbeddingResponse(String model, List<Double> embedding) {
}
