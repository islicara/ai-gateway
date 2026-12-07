package com.aigateway.controlplane.scoring;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OverloadRuleTest {

    private final OverloadRule rule = new OverloadRule(new OverloadProperties(2.0, 3));

    @Test
    void isNotOverloadedWithoutEnoughHistory() {
        assertThat(rule.sustained(List.of(500L, 500L), 60)).isFalse();
    }

    @Test
    void isOverloadedWhenEveryRecentMinuteIsAtLeastTwicePlan() {
        assertThat(rule.sustained(List.of(120L, 130L, 500L), 60)).isTrue();
    }

    @Test
    void oneQuietMinuteBreaksTheStreak() {
        assertThat(rule.sustained(List.of(500L, 119L, 500L), 60)).isFalse();
    }

    @Test
    void onlyTheMostRecentMinutesCount() {
        assertThat(rule.sustained(List.of(10L, 500L, 500L, 500L), 60)).isTrue();
    }

    @Test
    void scalesWithThePlan() {
        assertThat(rule.sustained(List.of(500L, 500L, 500L), 600)).isFalse();
    }
}
