package com.aigateway.controlplane.simulation;

import java.util.List;

public record RunResult(Mode mode, List<ClientRun> clients) {
}
