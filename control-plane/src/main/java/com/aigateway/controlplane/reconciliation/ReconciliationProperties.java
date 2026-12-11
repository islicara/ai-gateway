package com.aigateway.controlplane.reconciliation;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "reconciliation")
public record ReconciliationProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("true") boolean removeOrphans,
        @DefaultValue("1000") int maxRemovalsPerRun,
        @DefaultValue("true") boolean runOnStartup) {
}
