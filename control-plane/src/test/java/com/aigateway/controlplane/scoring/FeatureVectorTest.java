package com.aigateway.controlplane.scoring;

import com.aigateway.controlplane.stats.MinuteStats;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class FeatureVectorTest {

    @Test
    void derivesRatiosFromMinuteStats() {
        MinuteStats stats = new MinuteStats(100, "2026-12-05T00:00:00Z", 200, 20, 5, 40, 10, 17);

        FeatureVector vector = FeatureVector.from(stats);

        assertThat(vector.requests()).isEqualTo(200.0);
        assertThat(vector.clientErrorRatio()).isCloseTo(20.0 / 220.0, within(1e-9));
        assertThat(vector.rateLimitedRatio()).isCloseTo(0.2, within(1e-9));
        assertThat(vector.distinctPaths()).isEqualTo(17.0);
    }

    @Test
    void idleMinuteHasZeroRatios() {
        MinuteStats stats = new MinuteStats(100, "2026-12-05T00:00:00Z", 0, 0, 0, 0, 0, 0);

        FeatureVector vector = FeatureVector.from(stats);

        assertThat(vector.clientErrorRatio()).isEqualTo(0.0);
        assertThat(vector.rateLimitedRatio()).isEqualTo(0.0);
    }
}
