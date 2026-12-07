package com.aigateway.controlplane.simulation;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TokenBucketTest {

    @Test
    void startsFullAndRejectsOnceDrained() {
        TokenBucket bucket = new TokenBucket();

        assertThat(bucket.tryAcquire(0, 6, 3)).isTrue();
        assertThat(bucket.tryAcquire(0, 6, 3)).isTrue();
        assertThat(bucket.tryAcquire(0, 6, 3)).isTrue();
        assertThat(bucket.tryAcquire(0, 6, 3)).isFalse();
    }

    @Test
    void refillsAtTheConfiguredRate() {
        TokenBucket bucket = new TokenBucket();

        assertThat(bucket.tryAcquire(0, 60, 1)).isTrue();
        assertThat(bucket.tryAcquire(0.5, 60, 1)).isFalse();
        assertThat(bucket.tryAcquire(1.0, 60, 1)).isTrue();
    }

    @Test
    void loweringTheCapacityClampsExistingTokensImmediately() {
        TokenBucket bucket = new TokenBucket();
        assertThat(bucket.tryAcquire(0, 60, 20)).isTrue();

        assertThat(bucket.tryAcquire(0, 6, 2)).isTrue();
        assertThat(bucket.tryAcquire(0, 6, 2)).isTrue();
        assertThat(bucket.tryAcquire(0, 6, 2)).isFalse();
    }

    @Test
    void neverExceedsCapacityAfterALongIdlePeriod() {
        TokenBucket bucket = new TokenBucket();
        assertThat(bucket.tryAcquire(0, 60, 5)).isTrue();

        int allowed = 0;
        for (int i = 0; i < 10; i++) {
            if (bucket.tryAcquire(1000, 60, 5)) {
                allowed++;
            }
        }

        assertThat(allowed).isEqualTo(5);
    }
}
