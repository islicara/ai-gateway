package com.aigateway.controlplane.limits;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
public class RedisLimitStore implements LimitStore {

    private static final String KEY_PREFIX = "gw:limit:";

    private final StringRedisTemplate redis;

    public RedisLimitStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public Optional<StoredLimit> load(UUID clientId) {
        Map<Object, Object> fields = redis.opsForHash().entries(KEY_PREFIX + clientId);
        if (fields.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new StoredLimit(
                (int) integer(fields, "rpm"),
                (int) integer(fields, "burst"),
                decimal(fields, "factor"),
                decimal(fields, "score"),
                integer(fields, "minute"),
                integer(fields, "updated_at")));
    }

    @Override
    public void save(UUID clientId, StoredLimit limit, Duration ttl) {
        String key = KEY_PREFIX + clientId;
        redis.opsForHash().putAll(key, Map.of(
                "rpm", String.valueOf(limit.rpm()),
                "burst", String.valueOf(limit.burst()),
                "factor", String.valueOf(limit.factor()),
                "score", String.valueOf(limit.score()),
                "minute", String.valueOf(limit.minute()),
                "updated_at", String.valueOf(limit.updatedAt())));
        redis.expire(key, ttl);
    }

    @Override
    public void delete(UUID clientId) {
        redis.delete(KEY_PREFIX + clientId);
    }

    private static long integer(Map<Object, Object> fields, String name) {
        Object value = fields.get(name);
        return value == null ? 0 : Long.parseLong(value.toString());
    }

    private static double decimal(Map<Object, Object> fields, String name) {
        Object value = fields.get(name);
        return value == null ? 0 : Double.parseDouble(value.toString());
    }
}
