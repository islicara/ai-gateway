package com.aigateway.controlplane.reconciliation;

import com.aigateway.controlplane.domain.ApiKey;
import com.aigateway.controlplane.domain.Client;
import com.aigateway.controlplane.domain.Plan;
import com.aigateway.controlplane.redis.ApiKeyRedisPublisher;
import com.aigateway.controlplane.repository.ApiKeyRepository;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class KeyReconciler {

    private static final String KEY_PREFIX = "gw:key:";

    private final ApiKeyRepository apiKeys;
    private final StringRedisTemplate redis;
    private final ApiKeyRedisPublisher publisher;
    private final ReconciliationProperties properties;
    private final MeterRegistry registry;

    public KeyReconciler(ApiKeyRepository apiKeys, StringRedisTemplate redis, ApiKeyRedisPublisher publisher,
                         ReconciliationProperties properties, MeterRegistry registry) {
        this.apiKeys = apiKeys;
        this.redis = redis;
        this.publisher = publisher;
        this.properties = properties;
        this.registry = registry;
    }

    public synchronized ReconciliationReport reconcile() {
        Set<String> redisHashes = scanRedisKeyHashes();
        List<ApiKey> active = apiKeys.findActive(Client.Status.ACTIVE);

        Set<String> activeHashes = new HashSet<>();
        int alreadyCorrect = 0;
        int republished = 0;
        for (ApiKey key : active) {
            activeHashes.add(key.getKeyHash());
            Plan plan = key.getClient().getPlan();
            if (matches(key.getKeyHash(), key.getClient().getId(), plan)) {
                alreadyCorrect++;
            } else if (stillActive(key.getId())) {
                publisher.publish(key.getKeyHash(), key.getClient().getId(), plan);
                republished++;
            }
        }

        int removed = 0;
        boolean capReached = false;
        if (properties.removeOrphans()) {
            for (String hash : redisHashes) {
                if (activeHashes.contains(hash)) {
                    continue;
                }
                if (removed >= properties.maxRemovalsPerRun()) {
                    capReached = true;
                    break;
                }
                publisher.revoke(hash);
                removed++;
            }
        }

        registry.counter("controlplane.reconciliation.repairs", "action", "republished").increment(republished);
        registry.counter("controlplane.reconciliation.repairs", "action", "removed").increment(removed);
        return new ReconciliationReport(active.size(), alreadyCorrect, republished, removed, capReached);
    }

    private Set<String> scanRedisKeyHashes() {
        Set<String> hashes = new HashSet<>();
        ScanOptions options = ScanOptions.scanOptions().match(KEY_PREFIX + "*").count(500).build();
        try (Cursor<String> cursor = redis.scan(options)) {
            while (cursor.hasNext()) {
                hashes.add(cursor.next().substring(KEY_PREFIX.length()));
            }
        }
        return hashes;
    }

    private boolean matches(String keyHash, UUID clientId, Plan plan) {
        Map<Object, Object> existing = redis.opsForHash().entries(KEY_PREFIX + keyHash);
        return clientId.toString().equals(String.valueOf(existing.get("clientId")))
                && plan.getName().equals(String.valueOf(existing.get("plan")))
                && String.valueOf(plan.getRequestsPerMinute()).equals(String.valueOf(existing.get("rpm")))
                && String.valueOf(plan.getBurst()).equals(String.valueOf(existing.get("burst")));
    }

    private boolean stillActive(UUID keyId) {
        return apiKeys.findById(keyId)
                .map(key -> key.getRevokedAt() == null && key.getClient().getStatus() == Client.Status.ACTIVE)
                .orElse(false);
    }
}
