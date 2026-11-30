package com.aigateway.controlplane.api;

import com.aigateway.controlplane.api.AdminDtos.ClientResponse;
import com.aigateway.controlplane.api.AdminDtos.CreateClientRequest;
import com.aigateway.controlplane.api.AdminDtos.IssuedKeyResponse;
import com.aigateway.controlplane.domain.Client;
import com.aigateway.controlplane.service.ClientService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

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

    @GetMapping("/{id}")
    public ClientResponse get(@PathVariable UUID id) {
        return toResponse(service.getClient(id));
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
}
