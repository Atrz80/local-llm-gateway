package com.arengineering.llmgateway.model;

import java.util.List;

public record RagQueryResponse(String answer, List<SourceChunk> sources) {

    public record SourceChunk(String source, String text, double score) {
    }
}
