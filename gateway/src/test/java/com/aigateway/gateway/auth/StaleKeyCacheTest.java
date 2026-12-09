package com.aigateway.gateway.auth;

import com.aigateway.gateway.resilience.MutableClock;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class StaleKeyCacheTest {

    private static final ClientIdentity IDENTITY = new ClientIdentity("client-1", "pro", 600, 200);

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-08T10:00:00Z"));

    private StaleKeyCache cache(int maxSize) {
        return new StaleKeyCache(maxSize, Duration.ofMinutes(5), clock);
    }

    @Test
    void returnsAFreshEntry() {
        StaleKeyCache cache = cache(10);

        cache.put("hash-1", IDENTITY);

        assertThat(cache.get("hash-1")).contains(IDENTITY);
        assertThat(cache.get("unknown")).isEmpty();
    }

    @Test
    void expiresEntriesAfterTheStaleTtl() {
        StaleKeyCache cache = cache(10);
        cache.put("hash-1", IDENTITY);

        clock.advance(Duration.ofMinutes(5).plusSeconds(1));

        assertThat(cache.get("hash-1")).isEmpty();
        assertThat(cache.size()).isZero();
    }

    @Test
    void invalidateRemovesTheEntry() {
        StaleKeyCache cache = cache(10);
        cache.put("hash-1", IDENTITY);

        cache.invalidate("hash-1");

        assertThat(cache.get("hash-1")).isEmpty();
    }

    @Test
    void evictsTheLeastRecentlyUsedEntryAtCapacity() {
        StaleKeyCache cache = cache(2);
        cache.put("a", IDENTITY);
        cache.put("b", IDENTITY);
        cache.get("a");

        cache.put("c", IDENTITY);

        assertThat(cache.get("b")).isEmpty();
        assertThat(cache.get("a")).isPresent();
        assertThat(cache.get("c")).isPresent();
    }

    @Test
    void refreshingAnEntryExtendsItsLife() {
        StaleKeyCache cache = cache(10);
        cache.put("hash-1", IDENTITY);
        clock.advance(Duration.ofMinutes(4));
        cache.put("hash-1", IDENTITY);

        clock.advance(Duration.ofMinutes(4));

        assertThat(cache.get("hash-1")).isPresent();
    }
}
