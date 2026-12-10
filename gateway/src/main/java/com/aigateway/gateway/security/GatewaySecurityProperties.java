package com.aigateway.gateway.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;
import java.util.List;

@ConfigurationProperties(prefix = "gateway.security")
public record GatewaySecurityProperties(
        @DefaultValue List<String> trustedProxies,
        @DefaultValue("20") int failureLimit,
        @DefaultValue("1m") Duration failureWindow,
        @DefaultValue("5m") Duration lockDuration,
        @DefaultValue("10000") int maxTrackedAddresses) {
}
