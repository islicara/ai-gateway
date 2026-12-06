package com.aigateway.controlplane.limits;

import java.util.UUID;

public record LimitView(
        UUID clientId,
        int planRequestsPerMinute,
        int planBurst,
        int effectiveRequestsPerMinute,
        int effectiveBurst,
        double factor,
        boolean restricted,
        Double score,
        Long minute,
        String action) {
}
