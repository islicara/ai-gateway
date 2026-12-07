package com.aigateway.controlplane.simulation;

public record ClientMinute(int requests, int served, int rejected, int clientErrors, boolean restricted,
                           double factor, String dominantFeature) {
}
