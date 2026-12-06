package com.aigateway.gateway.ratelimit;

import reactor.core.publisher.Mono;

public interface ClientRateLimiter {

    Mono<Decision> tryAcquire(String clientId, int requestsPerMinute, int burst);

    record Decision(boolean allowed, long remaining, long retryAfterMillis, long limit, boolean degraded) {

        public Decision(boolean allowed, long remaining, long retryAfterMillis, boolean degraded) {
            this(allowed, remaining, retryAfterMillis, -1, degraded);
        }

        public static Decision failOpen() {
            return new Decision(true, -1, 0, -1, true);
        }
    }
}
