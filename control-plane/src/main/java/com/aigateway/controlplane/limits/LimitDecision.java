package com.aigateway.controlplane.limits;

public record LimitDecision(double factor, int rpm, int burst) {

    public boolean restricted() {
        return factor < 1.0;
    }
}
