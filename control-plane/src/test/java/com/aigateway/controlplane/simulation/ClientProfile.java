package com.aigateway.controlplane.simulation;

import java.util.function.IntFunction;

public record ClientProfile(String name, IntFunction<Behavior> behavior) {
}
