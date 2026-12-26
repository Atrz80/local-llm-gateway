package com.arengineering.llmgateway.rag;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InMemoryVectorStoreTest {

    @Test
    void searchReturnsClosestChunkFirst() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        store.add("doc-a", "about cats", List.of(1.0, 0.0));
        store.add("doc-b", "about dogs", List.of(0.0, 1.0));

        List<InMemoryVectorStore.ScoredChunk> hits = store.search(List.of(0.9, 0.1), 1);

        assertEquals(1, hits.size());
        assertEquals("doc-a", hits.get(0).source());
    }
}
