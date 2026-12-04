package com.aigateway.controlplane.stats;

public record MinuteStats(
        long minute,
        String start,
        long requests,
        long clientErrors,
        long serverErrors,
        long rateLimited,
        long averageLatencyMillis,
        long distinctPaths) {
}
