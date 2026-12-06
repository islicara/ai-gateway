package com.aigateway.controlplane.limits;

public class LimitPolicy {

    private final AdaptiveLimitProperties properties;

    public LimitPolicy(AdaptiveLimitProperties properties) {
        this.properties = properties;
    }

    public LimitDecision decide(int baseRpm, int baseBurst, double score, Double previousFactor) {
        double target = targetFactor(score);
        double factor;
        if (previousFactor == null || target <= previousFactor) {
            factor = target;
        } else {
            factor = Math.min(target, previousFactor + properties.recoveryPerMinute());
        }
        factor = Math.round(factor * 1000) / 1000.0;
        return new LimitDecision(factor, scale(baseRpm, factor), scale(baseBurst, factor));
    }

    private double targetFactor(double score) {
        double threshold = properties.activationThreshold();
        double reduction = Math.max(0.0, (score - threshold) / (1.0 - threshold));
        return Math.max(properties.minFactor(), Math.min(1.0, 1.0 - reduction));
    }

    private static int scale(int base, double factor) {
        return (int) Math.max(1, Math.round(base * factor));
    }
}
