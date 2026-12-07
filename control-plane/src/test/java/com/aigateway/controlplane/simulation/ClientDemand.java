package com.aigateway.controlplane.simulation;

import java.util.List;

public record ClientDemand(String id, String profile, int firstMalicious, List<MinuteDemand> minutes) {

    public boolean attacker() {
        return firstMalicious >= 0;
    }
}
