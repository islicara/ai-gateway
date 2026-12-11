package com.aigateway.controlplane.reconciliation;

import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReconciliationJob {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationJob.class);

    private final KeyReconciler reconciler;
    private final ReconciliationProperties properties;
    private final MeterRegistry registry;

    public ReconciliationJob(KeyReconciler reconciler, ReconciliationProperties properties, MeterRegistry registry) {
        this.reconciler = reconciler;
        this.properties = properties;
        this.registry = registry;
    }

    @Scheduled(cron = "${reconciliation.cron:0 */5 * * * *}")
    public void scheduled() {
        run();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void atStartup() {
        if (properties.runOnStartup()) {
            run();
        }
    }

    private void run() {
        if (!properties.enabled()) {
            return;
        }
        try {
            ReconciliationReport report = reconciler.reconcile();
            registry.counter("controlplane.reconciliation.runs", "outcome", "success").increment();
            if (report.republished() > 0 || report.removed() > 0) {
                log.warn("redis keys were out of sync with the database and were repaired republished={} removed={} capReached={}",
                        report.republished(), report.removed(), report.removalCapReached());
            }
        } catch (RuntimeException error) {
            registry.counter("controlplane.reconciliation.runs", "outcome", "failure").increment();
            log.warn("key reconciliation failed cause={}", error.toString());
        }
    }
}
