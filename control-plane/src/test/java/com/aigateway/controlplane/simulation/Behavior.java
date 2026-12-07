package com.aigateway.controlplane.simulation;

public record Behavior(double meanRequests, double errorFraction, int pathPool, double uniquePathFraction,
                       boolean malicious) {

    public static Behavior normal(double meanRequests) {
        return new Behavior(meanRequests, 0.02, 5, 0.0, false);
    }
}
