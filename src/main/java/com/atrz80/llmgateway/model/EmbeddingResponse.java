package com.atrz80.llmgateway.model;

import java.util.List;

public record EmbeddingResponse(String model, List<Double> embedding) {
}
