package com.aigateway.controlplane.scoring;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "scoring")
public record ScoringProperties(
        @DefaultValue("0.1") double alpha,
        @DefaultValue("10") int warmupObservations,
        @DefaultValue("2.0") double zLow,
        @DefaultValue("6.0") double zHigh,
        @DefaultValue("0.2") double relativeStdFloor,
        @DefaultValue("0.5") double freezeThreshold,
        @DefaultValue("30") int maxFrozenStreak) {
}
