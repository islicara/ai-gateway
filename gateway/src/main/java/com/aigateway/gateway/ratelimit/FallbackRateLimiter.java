package com.aigateway.gateway.ratelimit;

import com.aigateway.gateway.metrics.GatewayMetrics;
import com.aigateway.gateway.resilience.LogThrottle;
import com.aigateway.gateway.resilience.RedisGuard;
import com.aigateway.gateway.resilience.RedisUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.Duration;

public class FallbackRateLimiter implements ClientRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(FallbackRateLimiter.class);

    private final ClientRateLimiter delegate;
    private final LocalRateLimiter local;
    private final RedisGuard guard;
    private final Duration timeout;
    private final GatewayMetrics metrics;
    private final LogThrottle throttle = new LogThrottle(10_000, Clock.systemUTC());

    public FallbackRateLimiter(ClientRateLimiter delegate, LocalRateLimiter local, RedisGuard guard,
                               Duration timeout, GatewayMetrics metrics) {
        this.delegate = delegate;
        this.local = local;
        this.guard = guard;
        this.timeout = timeout;
        this.metrics = metrics;
    }

    @Override
    public Mono<Decision> tryAcquire(String clientId, int requestsPerMinute, int burst) {
        return guard.protect(Mono.defer(() -> delegate.tryAcquire(clientId, requestsPerMinute, burst)), timeout)
                .onErrorResume(error -> {
                    metrics.redisFallback("ratelimit");
                    if (!(error instanceof RedisUnavailableException) && throttle.tryAcquire()) {
                        log.warn("redis rate limiter unavailable, using local limits cause={}", error.toString());
                    }
                    return Mono.just(local.tryAcquire(clientId, requestsPerMinute, burst));
                });
    }
}
