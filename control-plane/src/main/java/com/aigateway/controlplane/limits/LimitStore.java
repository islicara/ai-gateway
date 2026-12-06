package com.aigateway.controlplane.limits;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

public interface LimitStore {

    Optional<StoredLimit> load(UUID clientId);

    void save(UUID clientId, StoredLimit limit, Duration ttl);

    void delete(UUID clientId);
}
