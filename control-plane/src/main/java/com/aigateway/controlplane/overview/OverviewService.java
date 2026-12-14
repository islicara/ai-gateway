package com.aigateway.controlplane.overview;

import com.aigateway.controlplane.domain.Client;
import com.aigateway.controlplane.limits.ActiveClientFinder;
import com.aigateway.controlplane.limits.LimitStore;
import com.aigateway.controlplane.limits.StoredLimit;
import com.aigateway.controlplane.repository.ApiKeyRepository;
import com.aigateway.controlplane.repository.ClientRepository;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class OverviewService {

    private static final String LIMIT_PREFIX = "gw:limit:";
    private static final int MAX_RESTRICTED = 20;

    private final ClientRepository clients;
    private final ApiKeyRepository apiKeys;
    private final ActiveClientFinder activeClients;
    private final LimitStore limits;
    private final StringRedisTemplate redis;
    private final Clock clock;

    public OverviewService(ClientRepository clients, ApiKeyRepository apiKeys, ActiveClientFinder activeClients,
                           LimitStore limits, StringRedisTemplate redis, Clock clock) {
        this.clients = clients;
        this.apiKeys = apiKeys;
        this.activeClients = activeClients;
        this.limits = limits;
        this.redis = redis;
        this.clock = clock;
    }

    public OverviewResponse overview() {
        Map<UUID, StoredLimit> restricted = restrictedLimits();
        Map<UUID, String> names = new HashMap<>();
        clients.findAllById(restricted.keySet()).forEach(client -> names.put(client.getId(), client.getName()));

        List<OverviewResponse.RestrictedClient> restrictedClients = restricted.entrySet().stream()
                .map(entry -> new OverviewResponse.RestrictedClient(
                        entry.getKey(),
                        names.getOrDefault(entry.getKey(), "unknown"),
                        entry.getValue().factor(),
                        entry.getValue().rpm(),
                        entry.getValue().burst(),
                        entry.getValue().score(),
                        entry.getValue().minute()))
                .sorted(Comparator.comparingDouble(OverviewResponse.RestrictedClient::factor))
                .limit(MAX_RESTRICTED)
                .toList();

        return new OverviewResponse(
                clients.count(),
                clients.countByStatus(Client.Status.ACTIVE),
                clients.countByStatus(Client.Status.SUSPENDED),
                apiKeys.countActive(Client.Status.ACTIVE),
                activeClients.recentlyActive().size(),
                restrictedClients,
                clock.instant().toString());
    }

    private Map<UUID, StoredLimit> restrictedLimits() {
        Map<UUID, StoredLimit> result = new HashMap<>();
        ScanOptions options = ScanOptions.scanOptions().match(LIMIT_PREFIX + "*").count(500).build();
        try (Cursor<String> cursor = redis.scan(options)) {
            while (cursor.hasNext()) {
                String key = cursor.next();
                try {
                    UUID clientId = UUID.fromString(key.substring(LIMIT_PREFIX.length()));
                    limits.load(clientId).ifPresent(limit -> result.put(clientId, limit));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        return result;
    }
}
