package com.arengineering.llmgateway.rag;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits text into overlapping chunks on whitespace boundaries.
 * Overlap keeps sentences that straddle a boundary retrievable.
 */
public final class TextChunker {

    private TextChunker() {
    }

    public static List<String> chunk(String text, int chunkSize, int overlap) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        if (chunkSize <= 0 || overlap < 0 || overlap >= chunkSize) {
            throw new IllegalArgumentException("require 0 <= overlap < chunkSize");
        }
        String normalized = text.replaceAll("\\s+", " ").trim();
        List<String> chunks = new ArrayList<>();
        int start = 0;
        while (start < normalized.length()) {
            int end = Math.min(start + chunkSize, normalized.length());
            if (end < normalized.length()) {
                int lastSpace = normalized.lastIndexOf(' ', end);
                if (lastSpace > start) {
                    end = lastSpace;
                }
            }
            chunks.add(normalized.substring(start, end).trim());
            if (end >= normalized.length()) {
                break;
            }
            start = Math.max(end - overlap, start + 1);
            // Skip a leading space so chunks do not start mid-word when possible.
            while (start < normalized.length() && normalized.charAt(start) == ' ') {
                start++;
            }
        }
        return chunks;
    }
}
