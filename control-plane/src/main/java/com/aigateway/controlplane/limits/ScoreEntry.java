package com.aigateway.controlplane.limits;

public record ScoreEntry(long minute, double score, boolean warmingUp, boolean frozen, boolean overloaded,
                         double factor) {
}
