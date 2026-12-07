package com.aigateway.controlplane.scoring;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AnomalyScorerOverloadTest {

    private static final ScoringProperties PROPERTIES = new ScoringProperties(0.1, 10, 2.0, 6.0, 0.2, 0.5, 30);
    private static final FeatureVector NORMAL = new FeatureVector(100, 0, 0, 5);

    private final AnomalyScorer scorer = new AnomalyScorer(PROPERTIES);

    @Test
    void overloadForcesTheMaximumScoreEvenDuringWarmup() {
        ScoringResult result = scorer.score(new FeatureVector(300, 0, 0, 3), Baseline.empty(), true);

        assertThat(result.warmingUp()).isTrue();
        assertThat(result.overloaded()).isTrue();
        assertThat(result.score()).isEqualTo(1.0);
    }

    @Test
    void overloadedMinutesDoNotTeachTheBaseline() {
        ScoringResult result = scorer.score(new FeatureVector(300, 0, 0, 3), Baseline.empty(), true);

        assertThat(result.frozen()).isTrue();
        assertThat(result.updatedBaseline().observations()).isZero();
    }

    @Test
    void withoutOverloadTheScoreIsUnchanged() {
        Baseline baseline = Baseline.empty();
        for (int i = 0; i < 20; i++) {
            baseline = scorer.score(NORMAL, baseline).updatedBaseline();
        }
        FeatureVector burst = new FeatureVector(150, 0, 0, 5);

        assertThat(scorer.score(burst, baseline, false).score()).isEqualTo(scorer.score(burst, baseline).score());
        assertThat(scorer.score(burst, baseline, false).overloaded()).isFalse();
    }
}
