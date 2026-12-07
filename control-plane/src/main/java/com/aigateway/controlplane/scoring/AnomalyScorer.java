package com.aigateway.controlplane.scoring;

import java.util.EnumMap;
import java.util.Map;

public class AnomalyScorer {

    private final ScoringProperties properties;

    public AnomalyScorer(ScoringProperties properties) {
        this.properties = properties;
    }

    public ScoringResult score(FeatureVector observation, Baseline baseline) {
        return score(observation, baseline, false);
    }

    public ScoringResult score(FeatureVector observation, Baseline baseline, boolean overloaded) {
        Map<Feature, ScoringResult.FeatureScore> details = new EnumMap<>(Feature.class);
        double complement = 1.0;

        for (Feature feature : Feature.values()) {
            Baseline.FeatureStat stat = baseline.stat(feature);
            double stdDev = effectiveStdDev(stat, feature);
            double value = observation.get(feature);
            double z = (value - stat.mean()) / stdDev;
            double featureScore = clamp((z - properties.zLow()) / (properties.zHigh() - properties.zLow()));
            details.put(feature, new ScoringResult.FeatureScore(value, stat.mean(), stdDev, z, featureScore));
            complement *= 1.0 - feature.weight() * featureScore;
        }

        boolean warmingUp = baseline.observations() < properties.warmupObservations();
        double anomalyScore = warmingUp ? 0.0 : 1.0 - complement;
        double score = overloaded ? 1.0 : anomalyScore;
        boolean frozen = (overloaded || !warmingUp)
                && score >= properties.freezeThreshold()
                && baseline.frozenStreak() < properties.maxFrozenStreak();
        Baseline next = frozen ? baseline.frozen() : baseline.updatedWith(observation, properties.alpha());

        return new ScoringResult(score, warmingUp, frozen, overloaded, details, next);
    }

    private double effectiveStdDev(Baseline.FeatureStat stat, Feature feature) {
        double learned = Math.sqrt(stat.variance());
        double relative = properties.relativeStdFloor() * Math.abs(stat.mean());
        return Math.max(learned, Math.max(relative, feature.absoluteStdFloor()));
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }
}
