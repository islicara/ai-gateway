package com.aigateway.controlplane.limits;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
public class ActiveClientFinder {

    private static final String ACTIVE_KEY = "gw:active";

    private final StringRedisTemplate redis;
    private final AdaptiveLimitProperties properties;
    private final Clock clock;

    public ActiveClientFinder(StringRedisTemplate redis, AdaptiveLimitProperties properties, Clock clock) {
        this.redis = redis;
        this.properties = properties;
        this.clock = clock;
    }

    public List<UUID> recentlyActive() {
        long since = clock.instant().getEpochSecond() - properties.activeWindowMinutes() * 60L;
        Set<String> members = redis.opsForZSet().rangeByScore(ACTIVE_KEY, since, Double.POSITIVE_INFINITY);
        List<UUID> clients = new ArrayList<>();
        if (members == null) {
            return clients;
        }
        for (String member : members) {
            try {
                clients.add(UUID.fromString(member));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return clients;
    }
}
