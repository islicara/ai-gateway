package com.aigateway.controlplane.limits;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "limits")
public record AdaptiveLimitProperties(
        @DefaultValue("0.2") double activationThreshold,
        @DefaultValue("0.1") double minFactor,
        @DefaultValue("0.1") double recoveryPerMinute,
        @DefaultValue("180") int ttlSeconds,
        @DefaultValue("15") int activeWindowMinutes) {
}
