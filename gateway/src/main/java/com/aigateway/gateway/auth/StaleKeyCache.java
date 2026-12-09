package com.aigateway.gateway.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public class StaleKeyCache {

    private record Verified(ClientIdentity identity, Instant verifiedAt) {}

    private final Map<String, Verified> entries;
    private final Duration staleTtl;
    private final Clock clock;

    public StaleKeyCache(int maxSize, Duration staleTtl, Clock clock) {
        this.staleTtl = staleTtl;
        this.clock = clock;
        this.entries = new LinkedHashMap<String, Verified>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Verified> eldest) {
                return size() > maxSize;
            }
        };
    }

    public synchronized void put(String keyHash, ClientIdentity identity) {
        entries.put(keyHash, new Verified(identity, clock.instant()));
    }

    public synchronized Optional<ClientIdentity> get(String keyHash) {
        Verified verified = entries.get(keyHash);
        if (verified == null) {
            return Optional.empty();
        }
        if (clock.instant().isAfter(verified.verifiedAt().plus(staleTtl))) {
            entries.remove(keyHash);
            return Optional.empty();
        }
        return Optional.of(verified.identity());
    }

    public synchronized void invalidate(String keyHash) {
        entries.remove(keyHash);
    }

    public synchronized int size() {
        return entries.size();
    }
}
