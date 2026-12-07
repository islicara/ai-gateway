package com.aigateway.controlplane.scoring;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "overload")
public record OverloadProperties(
        @DefaultValue("2.0") double multiplier,
        @DefaultValue("3") int minutes) {
}
