package com.aigateway.controlplane.simulation;

import java.util.List;

public final class Profiles {

    private Profiles() {}

    public static List<ClientProfile> standard() {
        return List.of(
                new ClientProfile("steady", m -> Behavior.normal(30)),
                new ClientProfile("diurnal", m -> Behavior.normal(25 + 15 * Math.sin(2 * Math.PI * m / 60.0))),
                new ClientProfile("growing", m -> Behavior.normal(20 + 25 * m / 89.0)),
                new ClientProfile("bursty-legit", m -> Behavior.normal(m >= 50 && m < 53 ? 90 : 20)),
                new ClientProfile("burst-attacker", m -> m >= 45 && m < 65
                        ? new Behavior(400, 0.0, 3, 0.0, true)
                        : Behavior.normal(25)),
                new ClientProfile("scraper", m -> m >= 45 && m < 70
                        ? new Behavior(90, 0.05, 3, 1.0, true)
                        : Behavior.normal(20)),
                new ClientProfile("credential-stuffer", m -> m >= 45 && m < 65
                        ? new Behavior(80, 0.95, 2, 0.0, true)
                        : Behavior.normal(10)),
                new ClientProfile("slow-ramp", m -> m >= 30
                        ? new Behavior(Math.min(600, 20 * Math.pow(1.06, m - 30)), 0.02, 5, 0.0, true)
                        : Behavior.normal(20)),
                new ClientProfile("abusive-from-start", m -> new Behavior(300, 0.1, 3, 0.0, true)));
    }
}
