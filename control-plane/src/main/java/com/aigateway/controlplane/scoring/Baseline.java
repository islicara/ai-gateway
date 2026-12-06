package com.aigateway.controlplane.scoring;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

public record Baseline(long observations, int frozenStreak, long lastMinute, double lastScore,
                       Map<Feature, FeatureStat> stats) {

    public record FeatureStat(double mean, double variance) {}

    public static Baseline empty() {
        Map<Feature, FeatureStat> stats = new EnumMap<>(Feature.class);
        for (Feature feature : Feature.values()) {
            stats.put(feature, new FeatureStat(0, 0));
        }
        return new Baseline(0, 0, -1, 0, Collections.unmodifiableMap(stats));
    }

    public FeatureStat stat(Feature feature) {
        return stats.get(feature);
    }

    public Baseline updatedWith(FeatureVector observation, double alpha) {
        Map<Feature, FeatureStat> next = new EnumMap<>(Feature.class);
        for (Feature feature : Feature.values()) {
            double value = observation.get(feature);
            FeatureStat current = stats.get(feature);
            if (observations == 0) {
                next.put(feature, new FeatureStat(value, 0));
            } else {
                double diff = value - current.mean();
                double increment = alpha * diff;
                double mean = current.mean() + increment;
                double variance = (1 - alpha) * (current.variance() + diff * increment);
                next.put(feature, new FeatureStat(mean, variance));
            }
        }
        return new Baseline(observations + 1, 0, lastMinute, lastScore, Collections.unmodifiableMap(next));
    }

    public Baseline frozen() {
        return new Baseline(observations, frozenStreak + 1, lastMinute, lastScore, stats);
    }

    public Baseline processed(long minute, double score) {
        return new Baseline(observations, frozenStreak, minute, score, stats);
    }
}
