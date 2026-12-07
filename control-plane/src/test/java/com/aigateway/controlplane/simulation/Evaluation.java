package com.aigateway.controlplane.simulation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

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
        final Map<String, Long> mistakeTriggers = new TreeMap<>();
        final Map<String, Long> recoveryTriggers = new TreeMap<>();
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
                        String trigger = minute > 0
                                ? adaptiveClient.minutes().get(minute - 1).dominantFeature()
                                : Simulator.NONE;
                        if (client.firstMalicious() >= 0 && minute > client.firstMalicious()) {
                            acc.recoveryMinutes++;
                            acc.recoveryTriggers.merge(trigger, 1L, Long::sum);
                        } else {
                            acc.falsePositiveMinutes++;
                            acc.mistakeTriggers.merge(trigger, 1L, Long::sum);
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
                acc.legitMinutes, acc.falsePositiveMinutes, acc.recoveryMinutes,
                acc.mistakeTriggers, acc.recoveryTriggers)));
        return new Summary(results);
    }
}
