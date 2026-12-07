package com.aigateway.controlplane.scoring;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FeatureWeightsTest {

    private final AnomalyScorer scorer = new AnomalyScorer(new ScoringProperties(0.1, 10, 2.0, 6.0, 0.2, 0.5, 30));

    @Test
    void theLimitersOwnRejectionsDoNotRaiseTheScore() {
        Baseline baseline = Baseline.empty();
        FeatureVector normal = new FeatureVector(100, 0, 0, 5);
        for (int i = 0; i < 20; i++) {
            baseline = scorer.score(normal, baseline).updatedBaseline();
        }

        ScoringResult result = scorer.score(new FeatureVector(100, 0, 0.9, 5), baseline);

        assertThat(result.score()).isEqualTo(0.0);
        assertThat(result.features().get(Feature.RATE_LIMITED_RATIO).score()).isEqualTo(1.0);
    }
}
