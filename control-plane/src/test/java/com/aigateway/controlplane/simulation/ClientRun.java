package com.aigateway.controlplane.simulation;

import java.util.List;

public record ClientRun(ClientDemand demand, List<ClientMinute> minutes) {
}
