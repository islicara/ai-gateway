package com.aigateway.gateway.resilience;

import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RedisGuardTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-08T10:00:00Z"));
    private final CircuitBreaker breaker = new CircuitBreaker(4, 2, 0.5, Duration.ofSeconds(10), 1, clock);
    private final RedisGuard guard = new RedisGuard(breaker);

    private void failTwice() {
        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> guard.protect(Mono.<String>error(new IllegalStateException("redis down")),
                    Duration.ofSeconds(1)).block())
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void passesResultsThrough() {
        assertThat(guard.protect(Mono.just("ok"), Duration.ofSeconds(1)).block()).isEqualTo("ok");
    }

    @Test
    void failuresOpenTheCircuitAndLaterCallsFailFast() {
        failTwice();
        AtomicBoolean subscribed = new AtomicBoolean();
        Mono<String> source = Mono.fromSupplier(() -> {
            subscribed.set(true);
            return "x";
        });

        assertThatThrownBy(() -> guard.protect(source, Duration.ofSeconds(1)).block())
                .isInstanceOf(RedisUnavailableException.class);

        assertThat(subscribed).isFalse();
        assertThat(breaker.state()).isEqualTo(CircuitBreaker.State.OPEN);
    }

    @Test
    void timeoutsCountAsFailures() {
        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> guard.protect(Mono.<String>never(), Duration.ofMillis(50)).block())
                    .hasRootCauseInstanceOf(TimeoutException.class);
        }

        assertThat(breaker.state()).isEqualTo(CircuitBreaker.State.OPEN);
    }

    @Test
    void recoversThroughAHalfOpenTrial() {
        failTwice();
        clock.advance(Duration.ofSeconds(10));

        assertThat(guard.protect(Mono.just("ok"), Duration.ofSeconds(1)).block()).isEqualTo("ok");

        assertThat(breaker.state()).isEqualTo(CircuitBreaker.State.CLOSED);
    }
}
