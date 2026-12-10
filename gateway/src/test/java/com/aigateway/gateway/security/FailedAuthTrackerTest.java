package com.aigateway.gateway.security;

import com.aigateway.gateway.resilience.MutableClock;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class FailedAuthTrackerTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-10T10:00:00Z"));

    private FailedAuthTracker tracker(int limit, int maxAddresses) {
        return new FailedAuthTracker(limit, Duration.ofMinutes(1), Duration.ofMinutes(5), maxAddresses, clock);
    }

    @Test
    void staysOpenBelowTheLimit() {
        FailedAuthTracker tracker = tracker(3, 100);

        assertThat(tracker.recordFailure("a").locked()).isFalse();
        assertThat(tracker.recordFailure("a").locked()).isFalse();
    }

    @Test
    void locksWhenTheLimitIsReached() {
        FailedAuthTracker tracker = tracker(3, 100);
        tracker.recordFailure("a");
        tracker.recordFailure("a");

        FailedAuthTracker.Outcome third = tracker.recordFailure("a");
        FailedAuthTracker.Outcome fourth = tracker.recordFailure("a");

        assertThat(third.locked()).isTrue();
        assertThat(third.newlyLocked()).isTrue();
        assertThat(third.retryAfter()).isEqualTo(Duration.ofMinutes(5));
        assertThat(fourth.locked()).isTrue();
        assertThat(fourth.newlyLocked()).isFalse();
    }

    @Test
    void theLockExpires() {
        FailedAuthTracker tracker = tracker(3, 100);
        for (int i = 0; i < 3; i++) {
            tracker.recordFailure("a");
        }

        clock.advance(Duration.ofMinutes(5).plusSeconds(1));

        assertThat(tracker.recordFailure("a").locked()).isFalse();
    }

    @Test
    void theCountingWindowResets() {
        FailedAuthTracker tracker = tracker(3, 100);
        tracker.recordFailure("a");
        tracker.recordFailure("a");

        clock.advance(Duration.ofSeconds(61));

        assertThat(tracker.recordFailure("a").locked()).isFalse();
        assertThat(tracker.recordFailure("a").locked()).isFalse();
    }

    @Test
    void addressesAreIndependent() {
        FailedAuthTracker tracker = tracker(2, 100);
        tracker.recordFailure("a");

        assertThat(tracker.recordFailure("a").locked()).isTrue();
        assertThat(tracker.recordFailure("b").locked()).isFalse();
    }

    @Test
    void aLimitOfZeroDisablesLocking() {
        FailedAuthTracker tracker = tracker(0, 100);

        for (int i = 0; i < 100; i++) {
            assertThat(tracker.recordFailure("a").locked()).isFalse();
        }
    }

    @Test
    void evictsTheLeastRecentlyUsedAddressAtCapacity() {
        FailedAuthTracker tracker = tracker(3, 2);
        tracker.recordFailure("a");
        tracker.recordFailure("a");
        tracker.recordFailure("b");
        tracker.recordFailure("c");

        assertThat(tracker.trackedAddresses()).isEqualTo(2);
        assertThat(tracker.recordFailure("a").locked()).isFalse();
    }
}
