package com.arengineering.llmgateway.rag;

import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Brute-force in-memory vector store. Fine for personal documents
 * (thousands of chunks); swap for pgvector/Qdrant if it ever outgrows that.
 */
@Component
public class InMemoryVectorStore {

    public record StoredChunk(String source, String text, List<Double> embedding) {
    }

    public record ScoredChunk(String source, String text, double score) {
    }

    private final List<StoredChunk> chunks = new CopyOnWriteArrayList<>();

    public void add(String source, String text, List<Double> embedding) {
        chunks.add(new StoredChunk(source, text, List.copyOf(embedding)));
    }

    public List<ScoredChunk> search(List<Double> queryEmbedding, int topK) {
        return chunks.stream()
                .map(chunk -> new ScoredChunk(
                        chunk.source(),
                        chunk.text(),
                        CosineSimilarity.between(queryEmbedding, chunk.embedding())))
                .sorted(Comparator.comparingDouble(ScoredChunk::score).reversed())
                .limit(Math.max(topK, 1))
                .toList();
    }

    public int size() {
        return chunks.size();
    }

    public void clear() {
        chunks.clear();
    }
}
