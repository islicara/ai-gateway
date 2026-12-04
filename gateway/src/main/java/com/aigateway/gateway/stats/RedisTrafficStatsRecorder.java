package com.aigateway.gateway.stats;

import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.List;

@Component
public class RedisTrafficStatsRecorder implements TrafficStatsRecorder {

    private static final String STATS_PREFIX = "gw:stats:";
    private static final String PATHS_PREFIX = "gw:paths:";
    private static final String ACTIVE_KEY = "gw:active";

    private final ReactiveStringRedisTemplate redis;
    private final RedisScript<Long> script;

    public RedisTrafficStatsRecorder(ReactiveStringRedisTemplate redis) {
        this.redis = redis;
        DefaultRedisScript<Long> loaded = new DefaultRedisScript<>();
        loaded.setLocation(new ClassPathResource("scripts/record_stats.lua"));
        loaded.setResultType(Long.class);
        this.script = loaded;
    }

    @Override
    public Mono<Void> record(String clientId, String path, int status, long latencyMillis) {
        List<String> keys = List.of(STATS_PREFIX + clientId, PATHS_PREFIX + clientId, ACTIVE_KEY);
        List<String> args = List.of(clientId, path, String.valueOf(status), String.valueOf(latencyMillis));
        return redis.execute(script, keys, args).then();
    }
}
