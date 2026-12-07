package com.aigateway.controlplane.simulation;

import com.aigateway.controlplane.limits.AdaptiveLimitProperties;
import com.aigateway.controlplane.scoring.OverloadProperties;
import com.aigateway.controlplane.scoring.OverloadRule;
import com.aigateway.controlplane.scoring.ScoringProperties;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SimulatorTest {

    private static final PlanLimits PLAN = new PlanLimits(60, 20);
    private static final ScoringProperties SCORING = new ScoringProperties(0.1, 10, 2.0, 6.0, 0.2, 0.5, 30);
    private static final AdaptiveLimitProperties LIMITS = new AdaptiveLimitProperties(0.2, 0.1, 0.1, 180, 15);

    private static final OverloadRule OVERLOAD = new OverloadRule(new OverloadProperties(2.0, 3));

    private final Simulator simulator = new Simulator(PLAN, SCORING, LIMITS, OVERLOAD);

    private static List<ClientDemand> burstAttacker() {
        List<ClientProfile> profiles = Profiles.standard().stream()
                .filter(profile -> profile.name().equals("burst-attacker"))
                .toList();
        return DemandGenerator.plan(profiles, 1, 90, 7);
    }

    private List<ClientMinute> minutes(Mode mode) {
        return simulator.run(mode, burstAttacker()).clients().get(0).minutes();
    }

    @Test
    void staticLimiterNeverRestricts() {
        assertThat(minutes(Mode.STATIC)).noneMatch(ClientMinute::restricted);
    }

    @Test
    void staticLimiterServesAtMostThePlanRateDuringSustainedOverload() {
        List<ClientMinute> minutes = minutes(Mode.STATIC);

        for (int minute = 46; minute < 65; minute++) {
            assertThat(minutes.get(minute).served()).isLessThanOrEqualTo(61);
        }
    }

    @Test
    void adaptiveLimiterRestrictsFromTheMinuteAfterTheAttackStarts() {
        List<ClientMinute> minutes = minutes(Mode.ADAPTIVE);

        assertThat(minutes.get(45).restricted()).isFalse();
        assertThat(minutes.get(46).restricted()).isTrue();
        assertThat(minutes.get(46).served()).isLessThanOrEqualTo(10);
    }

    @Test
    void adaptiveLimiterServesFarLessAttackTrafficThanStatic() {
        int staticServed = 0;
        int adaptiveServed = 0;
        List<ClientMinute> staticMinutes = minutes(Mode.STATIC);
        List<ClientMinute> adaptiveMinutes = minutes(Mode.ADAPTIVE);
        for (int minute = 45; minute < 65; minute++) {
            staticServed += staticMinutes.get(minute).served();
            adaptiveServed += adaptiveMinutes.get(minute).served();
        }

        assertThat(adaptiveServed).isLessThan(staticServed / 2);
    }

    @Test
    void adaptiveLimiterStartsRecoveringOnceTheAttackEnds() {
        List<ClientMinute> minutes = minutes(Mode.ADAPTIVE);

        assertThat(minutes.get(89).factor()).isGreaterThan(minutes.get(50).factor());
    }
}
