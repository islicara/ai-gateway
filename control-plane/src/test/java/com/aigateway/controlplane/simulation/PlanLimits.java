package com.aigateway.controlplane.simulation;

public record PlanLimits(int requestsPerMinute, int burst) {
}
