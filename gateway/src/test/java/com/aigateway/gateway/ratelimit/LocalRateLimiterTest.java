package com.aigateway.gateway.ratelimit;

import com.aigateway.gateway.resilience.MutableClock;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class LocalRateLimiterTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-08T10:00:00Z"));

    private LocalRateLimiter limiter(int maxClients) {
        return new LocalRateLimiter(maxClients, clock);
    }

    @Test
    void allowsTheBurstThenRejectsWithARetryHint() {
        LocalRateLimiter limiter = limiter(100);

        for (int i = 0; i < 3; i++) {
            assertThat(limiter.tryAcquire("client", 6, 3).allowed()).isTrue();
        }
        ClientRateLimiter.Decision rejected = limiter.tryAcquire("client", 6, 3);

        assertThat(rejected.allowed()).isFalse();
        assertThat(rejected.retryAfterMillis()).isBetween(9_999L, 10_001L);
    }

    @Test
    void refillsOverTime() {
        LocalRateLimiter limiter = limiter(100);

        assertThat(limiter.tryAcquire("client", 60, 1).allowed()).isTrue();
        assertThat(limiter.tryAcquire("client", 60, 1).allowed()).isFalse();
        clock.advance(Duration.ofSeconds(1));

        assertThat(limiter.tryAcquire("client", 60, 1).allowed()).isTrue();
    }

    @Test
    void decisionsAreMarkedDegradedAndCarryThePlanLimit() {
        ClientRateLimiter.Decision decision = limiter(100).tryAcquire("client", 600, 200);

        assertThat(decision.degraded()).isTrue();
        assertThat(decision.limit()).isEqualTo(600);
        assertThat(decision.remaining()).isEqualTo(199);
    }

    @Test
    void clientsHaveSeparateBuckets() {
        LocalRateLimiter limiter = limiter(100);

        assertThat(limiter.tryAcquire("a", 6, 1).allowed()).isTrue();
        assertThat(limiter.tryAcquire("a", 6, 1).allowed()).isFalse();
        assertThat(limiter.tryAcquire("b", 6, 1).allowed()).isTrue();
    }

    @Test
    void evictsTheLeastRecentlyUsedClientAtCapacity() {
        LocalRateLimiter limiter = limiter(2);
        assertThat(limiter.tryAcquire("a", 6, 1).allowed()).isTrue();
        assertThat(limiter.tryAcquire("a", 6, 1).allowed()).isFalse();

        limiter.tryAcquire("b", 6, 1);
        limiter.tryAcquire("c", 6, 1);

        assertThat(limiter.tryAcquire("a", 6, 1).allowed()).isTrue();
    }
}
