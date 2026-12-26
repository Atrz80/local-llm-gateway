package com.arengineering.llmgateway.rag;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextChunkerTest {

    @Test
    void shortTextIsOneChunk() {
        assertEquals(List.of("hello world"), TextChunker.chunk("hello world", 800, 120));
    }

    @Test
    void blankTextProducesNoChunks() {
        assertTrue(TextChunker.chunk("   ", 800, 120).isEmpty());
        assertTrue(TextChunker.chunk(null, 800, 120).isEmpty());
    }

    @Test
    void longTextIsSplitWithOverlap() {
        String text = "word ".repeat(400).trim();
        List<String> chunks = TextChunker.chunk(text, 200, 40);
        assertTrue(chunks.size() > 1);
        chunks.forEach(chunk -> assertTrue(chunk.length() <= 200));
    }

    @Test
    void invalidOverlapIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> TextChunker.chunk("some text", 100, 100));
    }
}
