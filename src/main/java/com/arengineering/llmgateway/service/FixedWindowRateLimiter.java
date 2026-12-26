package com.arengineering.llmgateway.service;

import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Fixed-window rate limiter: at most {@code limit} requests per client per minute.
 * Pure logic with an injectable clock so it can be unit tested without waiting.
 */
public class FixedWindowRateLimiter {

    private record Window(long minute, AtomicInteger count) {
    }

    private final int limitPerMinute;
    private final Clock clock;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public FixedWindowRateLimiter(int limitPerMinute) {
        this(limitPerMinute, Clock.systemUTC());
    }

    FixedWindowRateLimiter(int limitPerMinute, Clock clock) {
        this.limitPerMinute = limitPerMinute;
        this.clock = clock;
    }

    public boolean tryAcquire(String clientKey) {
        long currentMinute = Instant.now(clock).getEpochSecond() / 60;
        Window window = windows.compute(clientKey, (key, existing) ->
                (existing == null || existing.minute() != currentMinute)
                        ? new Window(currentMinute, new AtomicInteger(0))
                        : existing);
        return window.count().incrementAndGet() <= limitPerMinute;
    }
}
