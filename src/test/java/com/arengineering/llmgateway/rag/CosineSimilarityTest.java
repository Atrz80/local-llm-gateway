package com.arengineering.llmgateway.rag;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CosineSimilarityTest {

    @Test
    void identicalVectorsScoreOne() {
        assertEquals(1.0, CosineSimilarity.between(
                List.of(1.0, 2.0, 3.0), List.of(1.0, 2.0, 3.0)), 1e-9);
    }

    @Test
    void orthogonalVectorsScoreZero() {
        assertEquals(0.0, CosineSimilarity.between(
                List.of(1.0, 0.0), List.of(0.0, 1.0)), 1e-9);
    }

    @Test
    void oppositeVectorsScoreMinusOne() {
        assertEquals(-1.0, CosineSimilarity.between(
                List.of(1.0, 0.0), List.of(-1.0, 0.0)), 1e-9);
    }

    @Test
    void zeroVectorScoresZero() {
        assertEquals(0.0, CosineSimilarity.between(
                List.of(0.0, 0.0), List.of(1.0, 1.0)), 1e-9);
    }

    @Test
    void mismatchedDimensionsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> CosineSimilarity.between(
                List.of(1.0), List.of(1.0, 2.0)));
    }
}
