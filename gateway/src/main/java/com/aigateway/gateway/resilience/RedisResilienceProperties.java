package com.aigateway.gateway.resilience;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties(prefix = "resilience.redis")
public record RedisResilienceProperties(
        @DefaultValue("100ms") Duration limiterTimeout,
        @DefaultValue("250ms") Duration lookupTimeout,
        @DefaultValue("400ms") Duration statsTimeout,
        @DefaultValue("10") int windowSize,
        @DefaultValue("5") int minimumCalls,
        @DefaultValue("0.5") double failureRateThreshold,
        @DefaultValue("5s") Duration openDuration,
        @DefaultValue("2") int halfOpenCalls,
        @DefaultValue("5m") Duration keyCacheStaleTtl,
        @DefaultValue("10000") int keyCacheMaxSize,
        @DefaultValue("10000") int localLimiterMaxClients) {
}
