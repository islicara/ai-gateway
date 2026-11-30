package com.aigateway.controlplane.redis;

import com.aigateway.controlplane.domain.Plan;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

@Component
public class ApiKeyRedisPublisher {

    private static final String KEY_PREFIX = "gw:key:";

    private final StringRedisTemplate redis;

    public ApiKeyRedisPublisher(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void publish(String keyHash, UUID clientId, Plan plan) {
        redis.opsForHash().putAll(KEY_PREFIX + keyHash, Map.of(
                "clientId", clientId.toString(),
                "plan", plan.getName(),
                "rpm", String.valueOf(plan.getRequestsPerMinute()),
                "burst", String.valueOf(plan.getBurst())
        ));
    }

    public void revoke(String keyHash) {
        redis.delete(KEY_PREFIX + keyHash);
    }
}
