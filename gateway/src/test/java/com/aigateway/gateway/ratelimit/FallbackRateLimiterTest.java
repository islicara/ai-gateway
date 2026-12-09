package com.aigateway.gateway.ratelimit;

import com.aigateway.gateway.metrics.GatewayMetrics;
import com.aigateway.gateway.resilience.CircuitBreaker;
import com.aigateway.gateway.resilience.MutableClock;
import com.aigateway.gateway.resilience.RedisGuard;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class FallbackRateLimiterTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-08T10:00:00Z"));
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final GatewayMetrics metrics = new GatewayMetrics(registry);
    private final LocalRateLimiter local = new LocalRateLimiter(100, clock);
    private final RedisGuard guard = new RedisGuard(new CircuitBreaker(4, 2, 0.5, Duration.ofSeconds(10), 1, clock));

    private FallbackRateLimiter limiter(ClientRateLimiter delegate, Duration timeout) {
        return new FallbackRateLimiter(delegate, local, guard, timeout, metrics);
    }

    @Test
    void usesRedisWhenItAnswers() {
        FallbackRateLimiter limiter = limiter(
                (clientId, rpm, burst) -> Mono.just(new ClientRateLimiter.Decision(true, 9, 0, 600, false)),
                Duration.ofSeconds(1));

        ClientRateLimiter.Decision decision = limiter.tryAcquire("client", 600, 200).block();

        assertThat(decision.degraded()).isFalse();
        assertThat(decision.remaining()).isEqualTo(9);
        assertThat(registry.find("gateway.redis.fallbacks").counter()).isNull();
    }

    @Test
    void fallsBackToTheLocalLimiterWhenRedisFails() {
        FallbackRateLimiter limiter = limiter(
                (clientId, rpm, burst) -> Mono.error(new IllegalStateException("redis down")),
                Duration.ofSeconds(1));

        ClientRateLimiter.Decision decision = limiter.tryAcquire("client", 600, 200).block();

        assertThat(decision.degraded()).isTrue();
        assertThat(decision.allowed()).isTrue();
        assertThat(registry.get("gateway.redis.fallbacks").tag("component", "ratelimit").counter().count())
                .isEqualTo(1.0);
    }

    @Test
    void theFallbackStillEnforcesThePlanLimit() {
        FallbackRateLimiter limiter = limiter(
                (clientId, rpm, burst) -> Mono.error(new IllegalStateException("redis down")),
                Duration.ofSeconds(1));

        assertThat(limiter.tryAcquire("client", 6, 2).block().allowed()).isTrue();
        assertThat(limiter.tryAcquire("client", 6, 2).block().allowed()).isTrue();
        ClientRateLimiter.Decision rejected = limiter.tryAcquire("client", 6, 2).block();

        assertThat(rejected.allowed()).isFalse();
        assertThat(rejected.degraded()).isTrue();
        assertThat(rejected.retryAfterMillis()).isPositive();
    }

    @Test
    void skipsRedisEntirelyOnceTheCircuitIsOpen() {
        AtomicInteger calls = new AtomicInteger();
        FallbackRateLimiter limiter = limiter((clientId, rpm, burst) -> {
            calls.incrementAndGet();
            return Mono.error(new IllegalStateException("redis down"));
        }, Duration.ofSeconds(1));

        limiter.tryAcquire("client", 600, 200).block();
        limiter.tryAcquire("client", 600, 200).block();
        ClientRateLimiter.Decision decision = limiter.tryAcquire("client", 600, 200).block();

        assertThat(calls.get()).isEqualTo(2);
        assertThat(decision.degraded()).isTrue();
        assertThat(registry.get("gateway.redis.fallbacks").tag("component", "ratelimit").counter().count())
                .isEqualTo(3.0);
    }

    @Test
    void aTimeoutFallsBackToo() {
        FallbackRateLimiter limiter = limiter((clientId, rpm, burst) -> Mono.never(), Duration.ofMillis(50));

        ClientRateLimiter.Decision decision = limiter.tryAcquire("client", 600, 200).block();

        assertThat(decision.degraded()).isTrue();
        assertThat(decision.allowed()).isTrue();
    }
}
