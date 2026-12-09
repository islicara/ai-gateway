package com.aigateway.gateway.ratelimit;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;

public class LocalRateLimiter {

    private static final class Bucket {
        double tokens;
        long lastMillis;
    }

    private final Map<String, Bucket> buckets;
    private final Clock clock;

    public LocalRateLimiter(int maxClients, Clock clock) {
        this.clock = clock;
        this.buckets = new LinkedHashMap<String, Bucket>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Bucket> eldest) {
                return size() > maxClients;
            }
        };
    }

    public synchronized ClientRateLimiter.Decision tryAcquire(String clientId, int requestsPerMinute, int burst) {
        double rate = requestsPerMinute / 60.0;
        long nowMillis = clock.millis();

        Bucket bucket = buckets.get(clientId);
        if (bucket == null) {
            bucket = new Bucket();
            bucket.tokens = burst;
            bucket.lastMillis = nowMillis;
            buckets.put(clientId, bucket);
        }

        double elapsedSeconds = Math.max(0, nowMillis - bucket.lastMillis) / 1000.0;
        bucket.tokens = Math.min(burst, bucket.tokens + elapsedSeconds * rate);
        bucket.lastMillis = nowMillis;

        if (bucket.tokens >= 1) {
            bucket.tokens -= 1;
            return new ClientRateLimiter.Decision(true, (long) Math.floor(bucket.tokens), 0, requestsPerMinute, true);
        }
        long retryAfterMillis = (long) Math.ceil((1 - bucket.tokens) * 1000 / rate);
        return new ClientRateLimiter.Decision(false, 0, retryAfterMillis, requestsPerMinute, true);
    }
}
