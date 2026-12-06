package com.aigateway.controlplane.scoring;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class AnomalyScorerTest {

    private static final ScoringProperties DEFAULTS = new ScoringProperties(0.1, 10, 2.0, 6.0, 0.2, 0.5, 30);
    private static final FeatureVector NORMAL = new FeatureVector(100, 0, 0, 5);

    private final AnomalyScorer scorer = new AnomalyScorer(DEFAULTS);

    @Test
    void ewmaMeanAndVarianceFollowTheRecurrence() {
        Baseline baseline = Baseline.empty()
                .updatedWith(new FeatureVector(10, 0, 0, 0), 0.5)
                .updatedWith(new FeatureVector(20, 0, 0, 0), 0.5);

        assertThat(baseline.stat(Feature.REQUESTS).mean()).isCloseTo(15.0, within(1e-9));
        assertThat(baseline.stat(Feature.REQUESTS).variance()).isCloseTo(25.0, within(1e-9));
        assertThat(baseline.observations()).isEqualTo(2);
    }

    @Test
    void steadyTrafficScoresZero() {
        Baseline baseline = learn(scorer, NORMAL, 20);

        ScoringResult result = scorer.score(NORMAL, baseline);

        assertThat(result.score()).isEqualTo(0.0);
        assertThat(result.warmingUp()).isFalse();
    }

    @Test
    void normalJitterScoresZero() {
        Baseline baseline = Baseline.empty();
        for (int i = 0; i < 30; i++) {
            double requests = i % 2 == 0 ? 95 : 105;
            baseline = scorer.score(new FeatureVector(requests, 0, 0, 5), baseline).updatedBaseline();
        }

        ScoringResult result = scorer.score(new FeatureVector(108, 0, 0, 5), baseline);

        assertThat(result.score()).isEqualTo(0.0);
    }

    @Test
    void burstScoresNearOne() {
        Baseline baseline = learn(scorer, NORMAL, 20);

        ScoringResult result = scorer.score(new FeatureVector(700, 0, 0, 5), baseline);

        assertThat(result.score()).isGreaterThan(0.99);
    }

    @Test
    void moderateIncreaseScoresPartially() {
        Baseline baseline = learn(scorer, NORMAL, 20);

        ScoringResult result = scorer.score(new FeatureVector(150, 0, 0, 5), baseline);

        assertThat(result.score()).isCloseTo(0.125, within(0.001));
    }

    @Test
    void dropInTrafficIsNotAnomalous() {
        Baseline baseline = learn(scorer, NORMAL, 20);

        ScoringResult result = scorer.score(new FeatureVector(0, 0, 0, 0), baseline);

        assertThat(result.score()).isEqualTo(0.0);
    }

    @Test
    void warmupSuppressesScoreButStillLearns() {
        ScoringResult result = scorer.score(new FeatureVector(1000, 0, 0, 500), Baseline.empty());

        assertThat(result.warmingUp()).isTrue();
        assertThat(result.score()).isEqualTo(0.0);
        assertThat(result.updatedBaseline().observations()).isEqualTo(1);
    }

    @Test
    void moderateAnomaliesInSeveralFeaturesCompound() {
        Baseline baseline = learn(scorer, NORMAL, 20);

        ScoringResult result = scorer.score(new FeatureVector(170, 0.08, 0, 5), baseline);

        assertThat(result.score()).isCloseTo(0.6875, within(1e-6));
        assertThat(result.score()).isGreaterThan(result.features().get(Feature.REQUESTS).score());
        assertThat(result.score()).isGreaterThan(result.features().get(Feature.CLIENT_ERROR_RATIO).score());
    }

    @Test
    void anomalousObservationsFreezeTheBaseline() {
        Baseline baseline = learn(scorer, NORMAL, 20);

        ScoringResult result = scorer.score(new FeatureVector(1000, 0, 0, 5), baseline);

        assertThat(result.frozen()).isTrue();
        assertThat(result.updatedBaseline().frozenStreak()).isEqualTo(1);
        assertThat(result.updatedBaseline().observations()).isEqualTo(20);
        assertThat(result.updatedBaseline().stat(Feature.REQUESTS).mean()).isEqualTo(100.0);
    }

    @Test
    void baselineResumesLearningAfterMaxFrozenStreak() {
        AnomalyScorer shortFreeze = new AnomalyScorer(new ScoringProperties(0.1, 10, 2.0, 6.0, 0.2, 0.5, 3));
        FeatureVector surge = new FeatureVector(1000, 0, 0, 5);
        Baseline baseline = learn(shortFreeze, NORMAL, 20);

        for (int i = 0; i < 3; i++) {
            ScoringResult frozen = shortFreeze.score(surge, baseline);
            assertThat(frozen.frozen()).isTrue();
            baseline = frozen.updatedBaseline();
        }
        ScoringResult resumed = shortFreeze.score(surge, baseline);

        assertThat(resumed.frozen()).isFalse();
        assertThat(resumed.updatedBaseline().stat(Feature.REQUESTS).mean()).isGreaterThan(100.0);
        assertThat(resumed.updatedBaseline().frozenStreak()).isEqualTo(0);
    }

    private static Baseline learn(AnomalyScorer scorer, FeatureVector vector, int minutes) {
        Baseline baseline = Baseline.empty();
        for (int i = 0; i < minutes; i++) {
            baseline = scorer.score(vector, baseline).updatedBaseline();
        }
        return baseline;
    }
}
