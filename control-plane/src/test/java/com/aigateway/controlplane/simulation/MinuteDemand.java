package com.aigateway.controlplane.simulation;

import java.util.List;

public record MinuteDemand(List<Request> requests, int distinctPaths, boolean malicious) {
}
