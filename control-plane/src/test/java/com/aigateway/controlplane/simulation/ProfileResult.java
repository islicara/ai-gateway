package com.aigateway.controlplane.simulation;

import java.util.Map;

public record ProfileResult(
        String name,
        boolean attacker,
        int clients,
        long maliciousRequests,
        long staticMaliciousServed,
        long adaptiveMaliciousServed,
        long legitRequests,
        long staticLegitRejected,
        long adaptiveLegitRejected,
        int clientsRestricted,
        long restrictedMinutes,
        int detected,
        long detectionDelaySum,
        long legitMinutes,
        long falsePositiveMinutes,
        long recoveryMinutes,
        Map<String, Long> mistakeTriggers,
        Map<String, Long> recoveryTriggers) {

    public double staticServedShare() {
        return share(staticMaliciousServed, maliciousRequests);
    }

    public double adaptiveServedShare() {
        return share(adaptiveMaliciousServed, maliciousRequests);
    }

    public double staticRejectedShare() {
        return share(staticLegitRejected, legitRequests);
    }

    public double adaptiveRejectedShare() {
        return share(adaptiveLegitRejected, legitRequests);
    }

    public double meanDetectionDelay() {
        return detected == 0 ? Double.NaN : (double) detectionDelaySum / detected;
    }

    public int neverDetected() {
        return attacker ? clients - detected : 0;
    }

    private static double share(long part, long total) {
        return total == 0 ? 0.0 : (double) part / total;
    }
}
