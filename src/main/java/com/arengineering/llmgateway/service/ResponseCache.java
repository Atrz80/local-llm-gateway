package com.arengineering.llmgateway.service;

import com.arengineering.llmgateway.config.GatewayProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Small in-memory cache with TTL for identical chat requests.
 * Deliberately simple: this is a personal gateway, not a distributed cache.
 */
@Component
public class ResponseCache {

    private record Entry(String value, Instant expiresAt) {
    }

    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();
    private final Duration ttl;
    private final int maxEntries;
    private final Clock clock;

    @Autowired
    public ResponseCache(GatewayProperties properties) {
        this(properties.cache().ttl(), properties.cache().maxEntries(), Clock.systemUTC());
    }

    ResponseCache(Duration ttl, int maxEntries, Clock clock) {
        this.ttl = ttl;
        this.maxEntries = maxEntries;
        this.clock = clock;
    }

    public Optional<String> get(String key) {
        Entry entry = entries.get(key);
        if (entry == null) {
            return Optional.empty();
        }
        if (Instant.now(clock).isAfter(entry.expiresAt())) {
            entries.remove(key, entry);
            return Optional.empty();
        }
        return Optional.of(entry.value());
    }

    public void put(String key, String value) {
        if (entries.size() >= maxEntries) {
            evictExpired();
        }
        if (entries.size() >= maxEntries) {
            // Still full of live entries: drop an arbitrary one rather than grow unbounded.
            entries.keySet().stream().findFirst().ifPresent(entries::remove);
        }
        entries.put(key, new Entry(value, Instant.now(clock).plus(ttl)));
    }

    public int size() {
        return entries.size();
    }

    private void evictExpired() {
        Instant now = Instant.now(clock);
        entries.entrySet().removeIf(e -> now.isAfter(e.getValue().expiresAt()));
    }
}
