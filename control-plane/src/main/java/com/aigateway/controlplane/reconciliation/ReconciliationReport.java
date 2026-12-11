package com.aigateway.controlplane.reconciliation;

public record ReconciliationReport(
        int activeKeys,
        int alreadyCorrect,
        int republished,
        int removed,
        boolean removalCapReached) {
}
