package com.arengineering.llmgateway.service;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResponseCacheTest {

    private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void returnsValueBeforeExpiry() {
        ResponseCache cache = new ResponseCache(
                Duration.ofMinutes(10), 100, Clock.fixed(T0, ZoneOffset.UTC));
        cache.put("k", "v");
        assertEquals(Optional.of("v"), cache.get("k"));
    }

    @Test
    void expiresAfterTtl() {
        MutableClock clock = new MutableClock(T0);
        ResponseCache cache = new ResponseCache(Duration.ofMinutes(10), 100, clock);
        cache.put("k", "v");
        clock.advance(Duration.ofMinutes(11));
        assertTrue(cache.get("k").isEmpty());
    }

    @Test
    void respectsMaxEntries() {
        ResponseCache cache = new ResponseCache(
                Duration.ofMinutes(10), 2, Clock.fixed(T0, ZoneOffset.UTC));
        cache.put("a", "1");
        cache.put("b", "2");
        cache.put("c", "3");
        assertTrue(cache.size() <= 2);
    }

    static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant start) {
            this.now = start;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
