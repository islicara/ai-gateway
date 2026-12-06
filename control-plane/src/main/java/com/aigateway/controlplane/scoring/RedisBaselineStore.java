package com.aigateway.controlplane.scoring;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Component
public class RedisBaselineStore implements BaselineStore {

    private static final String KEY_PREFIX = "gw:baseline:";
    private static final Duration TTL = Duration.ofDays(7);

    private final StringRedisTemplate redis;

    public RedisBaselineStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public Baseline load(UUID clientId) {
        Map<Object, Object> fields = redis.opsForHash().entries(KEY_PREFIX + clientId);
        if (fields.isEmpty()) {
            return Baseline.empty();
        }
        Map<Feature, Baseline.FeatureStat> stats = new EnumMap<>(Feature.class);
        for (Feature feature : Feature.values()) {
            stats.put(feature, new Baseline.FeatureStat(
                    decimal(fields, feature.key() + "_mean"),
                    decimal(fields, feature.key() + "_var")));
        }
        return new Baseline(
                integer(fields, "obs"),
                (int) integer(fields, "frozen"),
                integer(fields, "last_minute"),
                decimal(fields, "last_score"),
                stats);
    }

    @Override
    public void save(UUID clientId, Baseline baseline) {
        Map<String, String> fields = new HashMap<>();
        fields.put("obs", String.valueOf(baseline.observations()));
        fields.put("frozen", String.valueOf(baseline.frozenStreak()));
        fields.put("last_minute", String.valueOf(baseline.lastMinute()));
        fields.put("last_score", String.valueOf(baseline.lastScore()));
        for (Feature feature : Feature.values()) {
            Baseline.FeatureStat stat = baseline.stat(feature);
            fields.put(feature.key() + "_mean", String.valueOf(stat.mean()));
            fields.put(feature.key() + "_var", String.valueOf(stat.variance()));
        }
        String key = KEY_PREFIX + clientId;
        redis.opsForHash().putAll(key, fields);
        redis.expire(key, TTL);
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
