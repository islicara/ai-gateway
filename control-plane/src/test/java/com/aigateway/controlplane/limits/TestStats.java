package com.aigateway.controlplane.limits;

import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Map;
import java.util.stream.IntStream;

final class TestStats {

    private TestStats() {}

    static void seedMinute(StringRedisTemplate redis, String clientId, long minute, int requests, int distinctPaths) {
        redis.opsForHash().putAll("gw:stats:" + clientId + ":" + minute, Map.of(
                "req", String.valueOf(requests),
                "err4xx", "0",
                "err5xx", "0",
                "limited", "0",
                "latency_ms", String.valueOf(requests * 10)));
        String[] paths = IntStream.range(0, distinctPaths).mapToObj(i -> "/p" + i).toArray(String[]::new);
        redis.opsForHyperLogLog().add("gw:paths:" + clientId + ":" + minute, paths);
    }
}
