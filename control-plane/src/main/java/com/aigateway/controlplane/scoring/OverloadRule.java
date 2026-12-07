package com.aigateway.controlplane.scoring;

import java.util.List;

public class OverloadRule {

    private final OverloadProperties properties;

    public OverloadRule(OverloadProperties properties) {
        this.properties = properties;
    }

    public int windowMinutes() {
        return properties.minutes();
    }

    public boolean sustained(List<Long> recentRequests, int planRequestsPerMinute) {
        int window = properties.minutes();
        if (recentRequests.size() < window) {
            return false;
        }
        double threshold = properties.multiplier() * planRequestsPerMinute;
        for (long requests : recentRequests.subList(recentRequests.size() - window, recentRequests.size())) {
            if (requests < threshold) {
                return false;
            }
        }
        return true;
    }
}
