package com.aigateway.controlplane.limits;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class AdaptiveLimitJob {

    private static final Logger log = LoggerFactory.getLogger(AdaptiveLimitJob.class);

    private final ActiveClientFinder finder;
    private final AdaptiveLimitService service;

    public AdaptiveLimitJob(ActiveClientFinder finder, AdaptiveLimitService service) {
        this.finder = finder;
        this.service = service;
    }

    @Scheduled(cron = "${scheduler.cron:5 * * * * *}")
    public void run() {
        for (UUID clientId : finder.recentlyActive()) {
            try {
                AdaptiveLimitService.Action action = service.update(clientId, null);
                if (action != AdaptiveLimitService.Action.UNCHANGED) {
                    log.info("limit update client={} action={}", clientId, action);
                }
            } catch (RuntimeException ex) {
                log.warn("limit update failed client={} cause={}", clientId, ex.toString());
            }
        }
    }
}
