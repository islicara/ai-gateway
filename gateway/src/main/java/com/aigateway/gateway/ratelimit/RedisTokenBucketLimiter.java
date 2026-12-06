package com.aigateway.gateway.ratelimit;

import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.List;

@Component
public class RedisTokenBucketLimiter implements ClientRateLimiter {

    private static final String BUCKET_PREFIX = "gw:bucket:";
    private static final String LIMIT_PREFIX = "gw:limit:";

    private final ReactiveStringRedisTemplate redis;
    private final RedisScript<String> script;

    public RedisTokenBucketLimiter(ReactiveStringRedisTemplate redis) {
        this.redis = redis;
        DefaultRedisScript<String> loaded = new DefaultRedisScript<>();
        loaded.setLocation(new ClassPathResource("scripts/token_bucket.lua"));
        loaded.setResultType(String.class);
        this.script = loaded;
    }

    @Override
    public Mono<Decision> tryAcquire(String clientId, int requestsPerMinute, int burst) {
        List<String> keys = List.of(BUCKET_PREFIX + clientId, LIMIT_PREFIX + clientId);
        List<String> args = List.of(String.valueOf(burst), String.valueOf(requestsPerMinute), "1");

        return redis.execute(script, keys, args)
                .next()
                .switchIfEmpty(Mono.error(new IllegalStateException("empty reply from rate limit script")))
                .map(RedisTokenBucketLimiter::parse);
    }

    private static Decision parse(String reply) {
        String[] parts = reply.split(",");
        return new Decision(
                parts[0].equals("1"),
                Long.parseLong(parts[1]),
                Long.parseLong(parts[2]),
                Long.parseLong(parts[3]),
                false);
    }
}
