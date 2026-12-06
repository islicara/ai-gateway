package com.aigateway.controlplane.limits;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class LimitPolicyTest {

    private final LimitPolicy policy = new LimitPolicy(new AdaptiveLimitProperties(0.2, 0.1, 0.1, 180, 15));

    @Test
    void scoresAtOrBelowTheActivationThresholdAreNotRestricted() {
        LimitDecision decision = policy.decide(60, 20, 0.2, null);

        assertThat(decision.factor()).isEqualTo(1.0);
        assertThat(decision.rpm()).isEqualTo(60);
        assertThat(decision.burst()).isEqualTo(20);
        assertThat(decision.restricted()).isFalse();
        assertThat(policy.decide(60, 20, 0.0, null).restricted()).isFalse();
    }

    @Test
    void midRangeScoresReduceTheLimitProportionally() {
        LimitDecision decision = policy.decide(60, 20, 0.6, null);

        assertThat(decision.factor()).isCloseTo(0.5, within(0.001));
        assertThat(decision.rpm()).isEqualTo(30);
        assertThat(decision.burst()).isEqualTo(10);
        assertThat(decision.restricted()).isTrue();
    }

    @Test
    void theHighestScoreHitsTheFloor() {
        LimitDecision decision = policy.decide(60, 20, 1.0, null);

        assertThat(decision.factor()).isCloseTo(0.1, within(0.001));
        assertThat(decision.rpm()).isEqualTo(6);
        assertThat(decision.burst()).isEqualTo(2);
    }

    @Test
    void limitsNeverDropBelowOne() {
        LimitDecision decision = policy.decide(5, 1, 1.0, null);

        assertThat(decision.rpm()).isEqualTo(1);
        assertThat(decision.burst()).isEqualTo(1);
    }

    @Test
    void tighteningIsImmediate() {
        assertThat(policy.decide(60, 20, 0.8, 0.8).factor()).isCloseTo(0.25, within(0.001));
        assertThat(policy.decide(60, 20, 1.0, 0.5).factor()).isCloseTo(0.1, within(0.001));
    }

    @Test
    void recoveryIsGradual() {
        LimitDecision decision = policy.decide(60, 20, 0.0, 0.3);

        assertThat(decision.factor()).isCloseTo(0.4, within(0.001));
        assertThat(decision.restricted()).isTrue();
    }

    @Test
    void recoveryDoesNotOvershootTheTarget() {
        LimitDecision decision = policy.decide(60, 20, 0.56, 0.5);

        assertThat(decision.factor()).isCloseTo(0.55, within(0.001));
    }

    @Test
    void fullRecoveryFromTheFloorTakesNineScoredMinutes() {
        double factor = 0.1;
        int steps = 0;
        LimitDecision decision = new LimitDecision(factor, 6, 2);

        while (decision.restricted()) {
            decision = policy.decide(60, 20, 0.0, decision.factor());
            steps++;
        }

        assertThat(steps).isEqualTo(9);
        assertThat(decision.factor()).isEqualTo(1.0);
        assertThat(decision.rpm()).isEqualTo(60);
    }
}
