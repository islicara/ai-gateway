package com.aigateway.controlplane.simulation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

public final class DemandGenerator {

    private DemandGenerator() {}

    public static MinuteDemand generate(Behavior behavior, Random random) {
        int count = behavior.meanRequests() <= 0 ? 0 : (int) Math.max(0L,
                Math.round(behavior.meanRequests() + Math.sqrt(behavior.meanRequests()) * random.nextGaussian()));
        double[] seconds = new double[count];
        for (int i = 0; i < count; i++) {
            seconds[i] = random.nextDouble() * 60.0;
        }
        Arrays.sort(seconds);
        List<Request> requests = new ArrayList<>(count);
        for (double second : seconds) {
            requests.add(new Request(second, random.nextDouble() < behavior.errorFraction()));
        }
        int unique = (int) Math.round(behavior.uniquePathFraction() * count);
        int distinct = Math.min(count, Math.min(count, behavior.pathPool()) + unique);
        return new MinuteDemand(requests, distinct, behavior.malicious());
    }

    public static List<ClientDemand> plan(List<ClientProfile> profiles, int clientsPerProfile, int minutes, long seed) {
        List<ClientDemand> clients = new ArrayList<>();
        int index = 0;
        for (ClientProfile profile : profiles) {
            for (int i = 0; i < clientsPerProfile; i++) {
                Random random = new Random(seed * 1_000_003L + index);
                List<MinuteDemand> demand = new ArrayList<>(minutes);
                int firstMalicious = -1;
                for (int minute = 0; minute < minutes; minute++) {
                    Behavior behavior = profile.behavior().apply(minute);
                    if (behavior.malicious() && firstMalicious < 0) {
                        firstMalicious = minute;
                    }
                    demand.add(generate(behavior, random));
                }
                clients.add(new ClientDemand(profile.name() + "-" + i, profile.name(), firstMalicious, demand));
                index++;
            }
        }
        return clients;
    }
}
