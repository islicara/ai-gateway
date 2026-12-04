package com.aigateway.gateway.stats;

import org.springframework.data.redis.core.ReactiveStringRedisTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class StatsTestSupport {

    private StatsTestSupport() {}

    static Map<String, Long> totals(ReactiveStringRedisTemplate redis, String clientId) {
        List<String> keys = redis.keys("gw:stats:" + clientId + ":*").collectList().block();
        Map<String, Long> totals = new HashMap<>();
        if (keys == null) {
            return totals;
        }
        for (String key : keys) {
            redis.opsForHash().entries(key).collectList().block().forEach(entry ->
                    totals.merge(String.valueOf(entry.getKey()),
                            Long.parseLong(String.valueOf(entry.getValue())), Long::sum));
        }
        return totals;
    }

    static long distinctPaths(ReactiveStringRedisTemplate redis, String clientId) {
        List<String> keys = redis.keys("gw:paths:" + clientId + ":*").collectList().block();
        if (keys == null || keys.isEmpty()) {
            return 0;
        }
        Long count = redis.opsForHyperLogLog().size(keys.toArray(new String[0])).block();
        return count == null ? 0 : count;
    }
}
