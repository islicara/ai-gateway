package com.aigateway.controlplane.scoring;

import java.util.Map;

public record ScoringResult(
        double score,
        boolean warmingUp,
        boolean frozen,
        boolean overloaded,
        Map<Feature, FeatureScore> features,
        Baseline updatedBaseline) {

    public record FeatureScore(double value, double baselineMean, double baselineStdDev, double zScore, double score) {}
}
