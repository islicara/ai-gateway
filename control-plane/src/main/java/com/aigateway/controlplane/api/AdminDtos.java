package com.aigateway.controlplane.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public final class AdminDtos {

    private AdminDtos() {}

    public record CreateClientRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank String plan) {}

    public record ClientResponse(UUID id, String name, String plan, String status) {}

    public record IssuedKeyResponse(UUID keyId, String apiKey, String prefix) {}

    public record ClientSummary(UUID id, String name, String plan, String status, String createdAt) {}

    public record ClientPageResponse(List<ClientSummary> items, int page, int size, long totalElements,
                                     int totalPages) {}

    public record KeySummary(UUID id, String prefix, String createdAt, String revokedAt) {}

    public record PlanResponse(String name, int requestsPerMinute, int burst) {}
}
