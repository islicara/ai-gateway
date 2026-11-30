package com.aigateway.controlplane.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public final class AdminDtos {

    private AdminDtos() {}

    public record CreateClientRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank String plan) {}

    public record ClientResponse(UUID id, String name, String plan, String status) {}

    public record IssuedKeyResponse(UUID keyId, String apiKey, String prefix) {}
}
