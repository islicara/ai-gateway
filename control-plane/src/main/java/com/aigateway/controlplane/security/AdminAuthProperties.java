package com.aigateway.controlplane.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;

@ConfigurationProperties(prefix = "admin.auth")
public record AdminAuthProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue List<String> hashes) {
}
