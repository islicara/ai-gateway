package com.aigateway.controlplane.overview;

import java.util.List;
import java.util.UUID;

public record OverviewResponse(
        long clients,
        long activeClients,
        long suspendedClients,
        long activeKeys,
        int recentlyActiveClients,
        List<RestrictedClient> restrictedClients,
        String generatedAt) {

    public record RestrictedClient(UUID clientId, String name, double factor, int requestsPerMinute, int burst,
                                   double score, long minute) {}
}
