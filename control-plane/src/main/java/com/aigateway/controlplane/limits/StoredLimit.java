package com.aigateway.controlplane.limits;

public record StoredLimit(int rpm, int burst, double factor, double score, long minute, long updatedAt) {
}
