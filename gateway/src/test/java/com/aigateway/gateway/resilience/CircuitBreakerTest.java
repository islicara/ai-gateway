package com.aigateway.gateway.resilience;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class CircuitBreakerTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-08T10:00:00Z"));

    private CircuitBreaker breaker() {
        return new CircuitBreaker(10, 4, 0.5, Duration.ofSeconds(10), 2, clock);
    }

    private static void fail(CircuitBreaker breaker, int times) {
        for (int i = 0; i < times; i++) {
            breaker.onFailure();
        }
    }

    private static void succeed(CircuitBreaker breaker, int times) {
        for (int i = 0; i < times; i++) {
            breaker.onSuccess();
        }
    }

    @Test
    void staysClosedBelowTheMinimumNumberOfCalls() {
        CircuitBreaker breaker = breaker();

        fail(breaker, 3);

        assertThat(breaker.state()).isEqualTo(CircuitBreaker.State.CLOSED);
        assertThat(breaker.tryAcquirePermission()).isTrue();
    }

    @Test
    void opensWhenTheFailureRateReachesTheThreshold() {
        CircuitBreaker breaker = breaker();

        succeed(breaker, 2);
        fail(breaker, 2);

        assertThat(breaker.state()).isEqualTo(CircuitBreaker.State.OPEN);
        assertThat(breaker.tryAcquirePermission()).isFalse();
    }

    @Test
    void doesNotOpenWhenFailuresStayBelowTheThreshold() {
        CircuitBreaker breaker = breaker();

        succeed(breaker, 3);
        fail(breaker, 1);

        assertThat(breaker.state()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void rejectsWhileOpenAndReportsTheRemainingWait() {
        CircuitBreaker breaker = breaker();
        fail(breaker, 4);

        clock.advance(Duration.ofSeconds(4));

        assertThat(breaker.tryAcquirePermission()).isFalse();
        assertThat(breaker.retryAfter()).isEqualTo(Duration.ofSeconds(6));
    }

    @Test
    void movesToHalfOpenAfterTheOpenDuration() {
        CircuitBreaker breaker = breaker();
        fail(breaker, 4);

        clock.advance(Duration.ofSeconds(10));

        assertThat(breaker.tryAcquirePermission()).isTrue();
        assertThat(breaker.state()).isEqualTo(CircuitBreaker.State.HALF_OPEN);
    }

    @Test
    void limitsTrialCallsInHalfOpen() {
        CircuitBreaker breaker = breaker();
        fail(breaker, 4);
        clock.advance(Duration.ofSeconds(10));

        assertThat(breaker.tryAcquirePermission()).isTrue();
        assertThat(breaker.tryAcquirePermission()).isTrue();
        assertThat(breaker.tryAcquirePermission()).isFalse();
    }

    @Test
    void closesAfterEnoughSuccessfulTrials() {
        CircuitBreaker breaker = breaker();
        fail(breaker, 4);
        clock.advance(Duration.ofSeconds(10));
        breaker.tryAcquirePermission();
        breaker.tryAcquirePermission();

        breaker.onSuccess();
        breaker.onSuccess();

        assertThat(breaker.state()).isEqualTo(CircuitBreaker.State.CLOSED);
        breaker.onFailure();
        assertThat(breaker.state()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void reopensWhenATrialFails() {
        CircuitBreaker breaker = breaker();
        fail(breaker, 4);
        clock.advance(Duration.ofSeconds(10));
        breaker.tryAcquirePermission();

        breaker.onFailure();

        assertThat(breaker.state()).isEqualTo(CircuitBreaker.State.OPEN);
        assertThat(breaker.tryAcquirePermission()).isFalse();
        clock.advance(Duration.ofSeconds(10));
        assertThat(breaker.tryAcquirePermission()).isTrue();
    }

    @Test
    void cancelReleasesATrialWithoutCountingIt() {
        CircuitBreaker breaker = breaker();
        fail(breaker, 4);
        clock.advance(Duration.ofSeconds(10));
        breaker.tryAcquirePermission();
        breaker.tryAcquirePermission();
        assertThat(breaker.tryAcquirePermission()).isFalse();

        breaker.onCancel();

        assertThat(breaker.state()).isEqualTo(CircuitBreaker.State.HALF_OPEN);
        assertThat(breaker.tryAcquirePermission()).isTrue();
    }

    @Test
    void oldResultsLeaveTheWindow() {
        CircuitBreaker breaker = new CircuitBreaker(4, 4, 0.5, Duration.ofSeconds(10), 2, clock);

        fail(breaker, 2);
        succeed(breaker, 4);
        fail(breaker, 1);

        assertThat(breaker.state()).isEqualTo(CircuitBreaker.State.CLOSED);
    }
}
