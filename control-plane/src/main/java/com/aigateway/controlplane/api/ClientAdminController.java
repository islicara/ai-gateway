package com.aigateway.controlplane.api;

import com.aigateway.controlplane.api.AdminDtos.ClientPageResponse;
import com.aigateway.controlplane.api.AdminDtos.ClientResponse;
import com.aigateway.controlplane.api.AdminDtos.ClientSummary;
import com.aigateway.controlplane.api.AdminDtos.CreateClientRequest;
import com.aigateway.controlplane.api.AdminDtos.IssuedKeyResponse;
import com.aigateway.controlplane.api.AdminDtos.KeySummary;
import com.aigateway.controlplane.domain.ApiKey;
import com.aigateway.controlplane.domain.Client;
import com.aigateway.controlplane.service.ClientService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/admin/clients")
public class ClientAdminController {

    private final ClientService service;

    public ClientAdminController(ClientService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<ClientResponse> create(@Valid @RequestBody CreateClientRequest request) {
        Client client = service.createClient(request.name(), request.plan());
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(client));
    }

    @GetMapping
    public ClientPageResponse list(
            @RequestParam(defaultValue = "") String query,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        Page<Client> result = service.listClients(query, page, size);
        List<ClientSummary> items = result.getContent().stream().map(this::toSummary).toList();
        return new ClientPageResponse(items, result.getNumber(), result.getSize(), result.getTotalElements(),
                result.getTotalPages());
    }

    @GetMapping("/{id}")
    public ClientResponse get(@PathVariable UUID id) {
        return toResponse(service.getClient(id));
    }

    @PostMapping("/{id}/suspend")
    public ClientResponse suspend(@PathVariable UUID id) {
        return toResponse(service.suspend(id));
    }

    @PostMapping("/{id}/activate")
    public ClientResponse activate(@PathVariable UUID id) {
        return toResponse(service.activate(id));
    }

    @GetMapping("/{id}/keys")
    public List<KeySummary> keys(@PathVariable UUID id) {
        return service.listKeys(id).stream().map(this::toKeySummary).toList();
    }

    @PostMapping("/{id}/keys")
    public ResponseEntity<IssuedKeyResponse> issueKey(@PathVariable UUID id) {
        ClientService.IssuedKey issued = service.issueKey(id);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new IssuedKeyResponse(issued.keyId(), issued.rawKey(), issued.prefix()));
    }

    @DeleteMapping("/{id}/keys/{keyId}")
    public ResponseEntity<Void> revokeKey(@PathVariable UUID id, @PathVariable UUID keyId) {
        service.revokeKey(id, keyId);
        return ResponseEntity.noContent().build();
    }

    private ClientResponse toResponse(Client c) {
        return new ClientResponse(c.getId(), c.getName(), c.getPlan().getName(), c.getStatus().name());
    }

    private ClientSummary toSummary(Client c) {
        return new ClientSummary(c.getId(), c.getName(), c.getPlan().getName(), c.getStatus().name(),
                c.getCreatedAt().toString());
    }

    private KeySummary toKeySummary(ApiKey key) {
        return new KeySummary(key.getId(), key.getKeyPrefix(), key.getCreatedAt().toString(),
                key.getRevokedAt() == null ? null : key.getRevokedAt().toString());
    }
}
