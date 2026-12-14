package com.aigateway.controlplane.service;

import com.aigateway.controlplane.domain.ApiKey;
import com.aigateway.controlplane.domain.Client;
import com.aigateway.controlplane.domain.Plan;
import com.aigateway.controlplane.redis.ApiKeyRedisPublisher;
import com.aigateway.controlplane.repository.ApiKeyRepository;
import com.aigateway.controlplane.repository.ClientRepository;
import com.aigateway.controlplane.repository.PlanRepository;
import com.aigateway.controlplane.security.ApiKeyGenerator;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class ClientService {

    public record IssuedKey(UUID keyId, String rawKey, String prefix) {}

    private final ClientRepository clients;
    private final PlanRepository plans;
    private final ApiKeyRepository apiKeys;
    private final ApiKeyGenerator generator;
    private final ApiKeyRedisPublisher publisher;

    public ClientService(ClientRepository clients, PlanRepository plans, ApiKeyRepository apiKeys,
                         ApiKeyGenerator generator, ApiKeyRedisPublisher publisher) {
        this.clients = clients;
        this.plans = plans;
        this.apiKeys = apiKeys;
        this.generator = generator;
        this.publisher = publisher;
    }

    @Transactional
    public Client createClient(String name, String planName) {
        Plan plan = plans.findByName(planName)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown plan: " + planName));
        return clients.save(new Client(UUID.randomUUID(), name, plan));
    }

    @Transactional(readOnly = true)
    public Client getClient(UUID id) {
        return clients.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Client not found"));
    }

    @Transactional(readOnly = true)
    public Page<Client> listClients(String query, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        String term = query == null ? "" : query.trim();
        return term.isEmpty() ? clients.findAll(pageable) : clients.findByNameContainingIgnoreCase(term, pageable);
    }

    @Transactional(readOnly = true)
    public List<ApiKey> listKeys(UUID clientId) {
        getClient(clientId);
        return apiKeys.findByClientIdOrderByCreatedAtDesc(clientId);
    }

    @Transactional(readOnly = true)
    public List<Plan> listPlans() {
        return plans.findAll(Sort.by("requestsPerMinute"));
    }

    @Transactional
    public IssuedKey issueKey(UUID clientId) {
        Client client = getClient(clientId);
        if (client.getStatus() != Client.Status.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Client is not active");
        }

        ApiKeyGenerator.GeneratedKey generated = generator.generate();
        ApiKey key = apiKeys.save(new ApiKey(UUID.randomUUID(), client, generated.prefix(), generated.hash()));

        Plan plan = client.getPlan();
        afterCommit(() -> publisher.publish(generated.hash(), client.getId(), plan));

        return new IssuedKey(key.getId(), generated.rawKey(), generated.prefix());
    }

    @Transactional
    public void revokeKey(UUID clientId, UUID keyId) {
        ApiKey key = apiKeys.findById(keyId)
                .filter(k -> k.getClient().getId().equals(clientId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Key not found"));

        if (key.getRevokedAt() == null) {
            key.setRevokedAt(Instant.now());
            String hash = key.getKeyHash();
            afterCommit(() -> publisher.revoke(hash));
        }
    }

    @Transactional
    public Client suspend(UUID clientId) {
        Client client = getClient(clientId);
        client.suspend();
        for (ApiKey key : apiKeys.findByClientIdAndRevokedAtIsNull(clientId)) {
            String hash = key.getKeyHash();
            afterCommit(() -> publisher.revoke(hash));
        }
        return client;
    }

    @Transactional
    public Client activate(UUID clientId) {
        Client client = getClient(clientId);
        client.activate();
        Plan plan = client.getPlan();
        for (ApiKey key : apiKeys.findByClientIdAndRevokedAtIsNull(clientId)) {
            String hash = key.getKeyHash();
            afterCommit(() -> publisher.publish(hash, client.getId(), plan));
        }
        return client;
    }

    private void afterCommit(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }
}
