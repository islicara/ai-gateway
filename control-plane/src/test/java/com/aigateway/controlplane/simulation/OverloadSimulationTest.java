package com.aigateway.controlplane.simulation;

import com.aigateway.controlplane.limits.AdaptiveLimitProperties;
import com.aigateway.controlplane.scoring.OverloadProperties;
import com.aigateway.controlplane.scoring.OverloadRule;
import com.aigateway.controlplane.scoring.ScoringProperties;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OverloadSimulationTest {

    private static final PlanLimits PLAN = new PlanLimits(60, 20);
    private static final ScoringProperties SCORING = new ScoringProperties(0.1, 10, 2.0, 6.0, 0.2, 0.5, 30);
    private static final AdaptiveLimitProperties LIMITS = new AdaptiveLimitProperties(0.2, 0.1, 0.1, 180, 15);
    private static final OverloadRule OVERLOAD = new OverloadRule(new OverloadProperties(2.0, 3));

    private final Simulator simulator = new Simulator(PLAN, SCORING, LIMITS, OVERLOAD);

    private static List<ClientDemand> abusiveFromStart() {
        List<ClientProfile> profiles = Profiles.standard().stream()
                .filter(profile -> profile.name().equals("abusive-from-start"))
                .toList();
        return DemandGenerator.plan(profiles, 1, 90, 7);
    }

    @Test
    void restrictsAClientThatIsOverloadedFromTheFirstMinute() {
        List<ClientMinute> minutes = simulator.run(Mode.ADAPTIVE, abusiveFromStart()).clients().get(0).minutes();

        assertThat(minutes.get(2).restricted()).isFalse();
        assertThat(minutes.get(3).restricted()).isTrue();
        assertThat(minutes.get(3).dominantFeature()).isNotNull();
        assertThat(minutes.get(4).served()).isLessThanOrEqualTo(10);
    }

    @Test
    void servesFarLessThanTheStaticLimiterOnceRestricted() {
        List<ClientMinute> staticMinutes = simulator.run(Mode.STATIC, abusiveFromStart()).clients().get(0).minutes();
        List<ClientMinute> adaptiveMinutes = simulator.run(Mode.ADAPTIVE, abusiveFromStart()).clients().get(0).minutes();
        int staticServed = 0;
        int adaptiveServed = 0;
        for (int minute = 3; minute < 90; minute++) {
            staticServed += staticMinutes.get(minute).served();
            adaptiveServed += adaptiveMinutes.get(minute).served();
        }

        assertThat(adaptiveServed).isLessThan(staticServed / 2);
    }
}
