package com.arengineering.llmgateway.service;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FixedWindowRateLimiterTest {

    @Test
    void allowsUpToTheLimitThenBlocks() {
        FixedWindowRateLimiter limiter = new FixedWindowRateLimiter(3,
                Clock.fixed(Instant.parse("2026-01-01T00:00:10Z"), ZoneOffset.UTC));
        assertTrue(limiter.tryAcquire("client"));
        assertTrue(limiter.tryAcquire("client"));
        assertTrue(limiter.tryAcquire("client"));
        assertFalse(limiter.tryAcquire("client"));
    }

    @Test
    void limitsArePerClient() {
        FixedWindowRateLimiter limiter = new FixedWindowRateLimiter(1,
                Clock.fixed(Instant.parse("2026-01-01T00:00:10Z"), ZoneOffset.UTC));
        assertTrue(limiter.tryAcquire("a"));
        assertTrue(limiter.tryAcquire("b"));
        assertFalse(limiter.tryAcquire("a"));
    }

    @Test
    void windowResetsNextMinute() {
        ResponseCacheTest.MutableClock clock =
                new ResponseCacheTest.MutableClock(Instant.parse("2026-01-01T00:00:10Z"));
        FixedWindowRateLimiter limiter = new FixedWindowRateLimiter(1, clock);
        assertTrue(limiter.tryAcquire("client"));
        assertFalse(limiter.tryAcquire("client"));
        clock.advance(Duration.ofMinutes(1));
        assertTrue(limiter.tryAcquire("client"));
    }
}
