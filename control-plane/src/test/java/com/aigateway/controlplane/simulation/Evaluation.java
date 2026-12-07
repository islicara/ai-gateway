package com.aigateway.controlplane.simulation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Evaluation {

    private Evaluation() {}

    private static final class Accumulator {
        boolean attacker;
        int clients;
        long maliciousRequests;
        long staticMaliciousServed;
        long adaptiveMaliciousServed;
        long legitRequests;
        long staticLegitRejected;
        long adaptiveLegitRejected;
        int clientsRestricted;
        long restrictedMinutes;
        int detected;
        long detectionDelaySum;
        long legitMinutes;
        long falsePositiveMinutes;
        long recoveryMinutes;
    }

    public static Summary summarize(List<ClientDemand> demand, RunResult staticRun, RunResult adaptiveRun) {
        Map<String, Accumulator> accumulators = new LinkedHashMap<>();

        for (int i = 0; i < demand.size(); i++) {
            ClientDemand client = demand.get(i);
            ClientRun staticClient = staticRun.clients().get(i);
            ClientRun adaptiveClient = adaptiveRun.clients().get(i);
            Accumulator acc = accumulators.computeIfAbsent(client.profile(), name -> new Accumulator());
            acc.attacker = client.attacker();
            acc.clients++;

            boolean everRestricted = false;
            int detectedAt = -1;

            for (int minute = 0; minute < client.minutes().size(); minute++) {
                MinuteDemand minuteDemand = client.minutes().get(minute);
                ClientMinute staticMinute = staticClient.minutes().get(minute);
                ClientMinute adaptiveMinute = adaptiveClient.minutes().get(minute);
                int requests = minuteDemand.requests().size();

                if (adaptiveMinute.restricted()) {
                    acc.restrictedMinutes++;
                    everRestricted = true;
                }

                if (minuteDemand.malicious()) {
                    acc.maliciousRequests += requests;
                    acc.staticMaliciousServed += staticMinute.served();
                    acc.adaptiveMaliciousServed += adaptiveMinute.served();
                    if (adaptiveMinute.restricted() && detectedAt < 0) {
                        detectedAt = minute;
                    }
                } else {
                    acc.legitRequests += requests;
                    acc.staticLegitRejected += staticMinute.rejected();
                    acc.adaptiveLegitRejected += adaptiveMinute.rejected();
                    acc.legitMinutes++;
                    if (adaptiveMinute.restricted()) {
                        if (client.firstMalicious() >= 0 && minute > client.firstMalicious()) {
                            acc.recoveryMinutes++;
                        } else {
                            acc.falsePositiveMinutes++;
                        }
                    }
                }
            }

            if (everRestricted) {
                acc.clientsRestricted++;
            }
            if (client.attacker() && detectedAt >= 0) {
                acc.detected++;
                acc.detectionDelaySum += detectedAt - client.firstMalicious();
            }
        }

        List<ProfileResult> results = new ArrayList<>();
        accumulators.forEach((name, acc) -> results.add(new ProfileResult(
                name, acc.attacker, acc.clients,
                acc.maliciousRequests, acc.staticMaliciousServed, acc.adaptiveMaliciousServed,
                acc.legitRequests, acc.staticLegitRejected, acc.adaptiveLegitRejected,
                acc.clientsRestricted, acc.restrictedMinutes,
                acc.detected, acc.detectionDelaySum,
                acc.legitMinutes, acc.falsePositiveMinutes, acc.recoveryMinutes)));
        return new Summary(results);
    }
}
