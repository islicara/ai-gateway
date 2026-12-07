package com.aigateway.controlplane.scoring;

public enum Feature {

    REQUESTS("requests", 1.0, 1.0),
    CLIENT_ERROR_RATIO("client_error_ratio", 1.0, 0.02),
    RATE_LIMITED_RATIO("rate_limited_ratio", 0.0, 0.02),
    DISTINCT_PATHS("distinct_paths", 1.0, 1.0);

    private final String key;
    private final double weight;
    private final double absoluteStdFloor;

    Feature(String key, double weight, double absoluteStdFloor) {
        this.key = key;
        this.weight = weight;
        this.absoluteStdFloor = absoluteStdFloor;
    }

    public String key() {
        return key;
    }

    public double weight() {
        return weight;
    }

    public double absoluteStdFloor() {
        return absoluteStdFloor;
    }
}
