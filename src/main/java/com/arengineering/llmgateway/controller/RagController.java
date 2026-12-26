package com.arengineering.llmgateway.controller;

import com.arengineering.llmgateway.model.RagIngestRequest;
import com.arengineering.llmgateway.model.RagQueryRequest;
import com.arengineering.llmgateway.model.RagQueryResponse;
import com.arengineering.llmgateway.service.RagService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import com.arengineering.llmgateway.rag.InMemoryVectorStore;

import java.util.Map;

@RestController
@RequestMapping("/api/rag")
public class RagController {

    private final RagService ragService;
    private final InMemoryVectorStore store;

    public RagController(RagService ragService, InMemoryVectorStore store) {
        this.ragService = ragService;
        this.store = store;
    }

    @PostMapping("/ingest")
    public Mono<Map<String, Object>> ingest(@Valid @RequestBody RagIngestRequest request) {
        return ragService.ingest(request.source(), request.text())
                .map(chunks -> Map.of(
                        "source", request.source(),
                        "chunksIngested", chunks,
                        "totalChunks", store.size()));
    }

    @PostMapping("/query")
    public Mono<RagQueryResponse> query(@Valid @RequestBody RagQueryRequest request) {
        int topK = (request.topK() == null) ? 4 : request.topK();
        return ragService.query(request.model(), request.question(), topK);
    }

    @DeleteMapping
    public Mono<Map<String, Object>> clear() {
        store.clear();
        return Mono.just(Map.of("totalChunks", 0));
    }
}
