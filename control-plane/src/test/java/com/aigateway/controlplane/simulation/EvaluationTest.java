package com.aigateway.controlplane.simulation;

import com.aigateway.controlplane.limits.AdaptiveLimitProperties;
import com.aigateway.controlplane.scoring.ScoringProperties;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EvaluationTest {

    private static final long SEED = 42;
    private static final int MINUTES = 90;
    private static final int CLIENTS_PER_PROFILE = 5;

    private static final PlanLimits PLAN = new PlanLimits(60, 20);
    private static final ScoringProperties SCORING = new ScoringProperties(0.1, 10, 2.0, 6.0, 0.2, 0.5, 30);
    private static final AdaptiveLimitProperties LIMITS = new AdaptiveLimitProperties(0.2, 0.1, 0.1, 180, 15);

    @Test
    void adaptiveLimiterBlocksAttacksWithoutPunishingLegitimateTraffic() throws IOException {
        Summary summary = evaluate(SEED);
        String report = ReportBuilder.build(summary, scenario(SEED));
        write(report);

        assertThat(summary.adaptiveAttackServedShare()).isLessThan(summary.staticAttackServedShare());
        for (String name : List.of("burst-attacker", "scraper", "credential-stuffer")) {
            ProfileResult profile = summary.profile(name);
            assertThat(profile.adaptiveServedShare()).as(name).isLessThan(profile.staticServedShare() * 0.5);
            assertThat(profile.neverDetected()).as(name).isZero();
        }
        assertThat(summary.adaptiveLegitRejectedShare()).isLessThan(0.10);
    }

    @Test
    void evaluationIsDeterministic() {
        String first = ReportBuilder.build(evaluate(SEED), scenario(SEED));
        String second = ReportBuilder.build(evaluate(SEED), scenario(SEED));

        assertThat(first).isEqualTo(second);
    }

    private static Summary evaluate(long seed) {
        List<ClientDemand> demand = DemandGenerator.plan(Profiles.standard(), CLIENTS_PER_PROFILE, MINUTES, seed);
        Simulator simulator = new Simulator(PLAN, SCORING, LIMITS);
        return Evaluation.summarize(demand, simulator.run(Mode.STATIC, demand), simulator.run(Mode.ADAPTIVE, demand));
    }

    private static String scenario(long seed) {
        int profiles = Profiles.standard().size();
        return "Simulated " + MINUTES + " minutes of traffic for " + (profiles * CLIENTS_PER_PROFILE)
                + " clients (" + CLIENTS_PER_PROFILE + " for each of " + profiles + " profiles) on a plan of "
                + PLAN.requestsPerMinute() + " requests per minute with burst " + PLAN.burst() + ". Seed " + seed + ".\n\n"
                + "Scorer: alpha " + SCORING.alpha() + ", warm-up " + SCORING.warmupObservations()
                + " minutes, z ramp " + SCORING.zLow() + " to " + SCORING.zHigh()
                + ", relative deviation floor " + SCORING.relativeStdFloor()
                + ", freeze at score " + SCORING.freezeThreshold() + " for at most " + SCORING.maxFrozenStreak()
                + " minutes. Limits: activation " + LIMITS.activationThreshold() + ", minimum factor "
                + LIMITS.minFactor() + ", recovery " + LIMITS.recoveryPerMinute() + " per minute.";
    }

    private static void write(String report) throws IOException {
        String configured = System.getProperty("evaluation.output");
        Path output = Path.of(configured != null ? configured : "target/evaluation-report.md");
        Path parent = output.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(output, report);
        System.out.println(report);
    }
}
