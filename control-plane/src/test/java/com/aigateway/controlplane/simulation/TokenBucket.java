package com.aigateway.controlplane.simulation;

public class TokenBucket {

    private double tokens;
    private double lastSeconds;
    private boolean initialized;

    public boolean tryAcquire(double nowSeconds, double requestsPerMinute, double capacity) {
        double rate = requestsPerMinute / 60.0;
        if (!initialized) {
            tokens = capacity;
            lastSeconds = nowSeconds;
            initialized = true;
        }
        double elapsed = Math.max(0, nowSeconds - lastSeconds);
        tokens = Math.min(capacity, tokens + elapsed * rate);
        lastSeconds = nowSeconds;
        if (tokens >= 1) {
            tokens -= 1;
            return true;
        }
        return false;
    }
}
