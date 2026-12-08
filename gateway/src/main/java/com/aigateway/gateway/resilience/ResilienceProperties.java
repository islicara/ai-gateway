package com.aigateway.gateway.resilience;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties(prefix = "resilience")
public record ResilienceProperties(
        @DefaultValue("1s") Duration connectTimeout,
        @DefaultValue("5s") Duration responseTimeout,
        @DefaultValue("2") int retries,
        @DefaultValue("0.5") double failureRateThreshold,
        @DefaultValue("20") int windowSize,
        @DefaultValue("10") int minimumCalls,
        @DefaultValue("10s") Duration openDuration,
        @DefaultValue("3") int halfOpenCalls) {
}
