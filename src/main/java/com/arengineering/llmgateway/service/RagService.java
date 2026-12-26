package com.arengineering.llmgateway.service;

import com.arengineering.llmgateway.model.ChatRequest;
import com.arengineering.llmgateway.model.RagQueryResponse;
import com.arengineering.llmgateway.rag.InMemoryVectorStore;
import com.arengineering.llmgateway.rag.TextChunker;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class RagService {

    static final int CHUNK_SIZE = 800;
    static final int CHUNK_OVERLAP = 120;

    private final OllamaClient ollama;
    private final InMemoryVectorStore store;

    public RagService(OllamaClient ollama, InMemoryVectorStore store) {
        this.ollama = ollama;
        this.store = store;
    }

    public Mono<Integer> ingest(String source, String text) {
        List<String> chunks = TextChunker.chunk(text, CHUNK_SIZE, CHUNK_OVERLAP);
        return Flux.fromIterable(chunks)
                .concatMap(chunk -> ollama.embed(null, chunk)
                        .doOnNext(embedding -> store.add(source, chunk, embedding)))
                .count()
                .map(Long::intValue);
    }

    public Mono<RagQueryResponse> query(String model, String question, int topK) {
        return ollama.embed(null, question)
                .flatMap(queryEmbedding -> {
                    List<InMemoryVectorStore.ScoredChunk> hits = store.search(queryEmbedding, topK);
                    String context = hits.stream()
                            .map(hit -> "[" + hit.source() + "] " + hit.text())
                            .collect(Collectors.joining("\n\n"));
                    String prompt = """
                            Answer the question using only the context below.
                            If the context does not contain the answer, say so.

                            Context:
                            %s

                            Question: %s
                            """.formatted(context, question);
                    ChatRequest chat = new ChatRequest(model,
                            List.of(new ChatRequest.Message("user", prompt)), 0.2);
                    return ollama.chat(chat).map(answer -> new RagQueryResponse(
                            answer,
                            hits.stream()
                                    .map(hit -> new RagQueryResponse.SourceChunk(
                                            hit.source(), hit.text(), hit.score()))
                                    .toList()));
                });
    }
}
