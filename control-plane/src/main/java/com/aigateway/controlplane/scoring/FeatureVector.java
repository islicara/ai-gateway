package com.aigateway.controlplane.scoring;

import com.aigateway.controlplane.stats.MinuteStats;

public record FeatureVector(double requests, double clientErrorRatio, double rateLimitedRatio, double distinctPaths) {

    private static final double ERROR_RATIO_PRIOR_REQUESTS = 20.0;

    public static FeatureVector from(MinuteStats stats) {
        double requests = stats.requests();
        double clientErrorRatio = stats.clientErrors() / (requests + ERROR_RATIO_PRIOR_REQUESTS);
        double rateLimitedRatio = requests == 0 ? 0 : stats.rateLimited() / requests;
        return new FeatureVector(requests, clientErrorRatio, rateLimitedRatio, stats.distinctPaths());
    }

    public double get(Feature feature) {
        return switch (feature) {
            case REQUESTS -> requests;
            case CLIENT_ERROR_RATIO -> clientErrorRatio;
            case RATE_LIMITED_RATIO -> rateLimitedRatio;
            case DISTINCT_PATHS -> distinctPaths;
        };
    }
}
