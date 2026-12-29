package com.aigateway.controlplane.simulation;

import com.aigateway.controlplane.limits.AdaptiveLimitProperties;
import com.aigateway.controlplane.scoring.OverloadProperties;
import com.aigateway.controlplane.scoring.OverloadRule;
import com.aigateway.controlplane.scoring.ScoringProperties;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EvaluationTest {

    private static final long TUNING_SEED = 42;
    private static final long HOLDOUT_SEED = 1001;
    private static final int MINUTES = 90;
    private static final int CLIENTS_PER_PROFILE = 5;

    private static final PlanLimits PLAN = new PlanLimits(60, 20);
    private static final ScoringProperties SCORING = new ScoringProperties(0.1, 10, 2.0, 6.0, 0.2, 0.5, 30);
    private static final AdaptiveLimitProperties LIMITS = new AdaptiveLimitProperties(0.2, 0.1, 0.1, 180, 15);
    private static final OverloadProperties OVERLOAD_PROPERTIES = new OverloadProperties(2.0, 3);

    @Test
    void adaptiveLimiterBlocksAttacksWithoutPunishingLegitimateTraffic() throws IOException {
        Map<String, Summary> sections = sections();
        write(ReportBuilder.build(scenario(), sections));
        writeJson(ReportJson.build(scenario(), sections));

        sections.forEach((title, summary) -> {
            assertThat(summary.adaptiveAttackServedShare()).as(title)
                    .isLessThan(summary.staticAttackServedShare() * 0.35);
            for (String name : List.of("burst-attacker", "scraper", "credential-stuffer", "abusive-from-start")) {
                ProfileResult profile = summary.profile(name);
                assertThat(profile.adaptiveServedShare()).as(title + " " + name)
                        .isLessThan(profile.staticServedShare() * 0.5);
                assertThat(profile.neverDetected()).as(title + " " + name).isZero();
            }
            ProfileResult slowRamp = summary.profile("slow-ramp");
            assertThat(slowRamp.neverDetected()).as(title + " slow-ramp").isZero();
            assertThat(slowRamp.adaptiveServedShare()).as(title + " slow-ramp").isLessThan(slowRamp.staticServedShare() * 0.7);
            assertThat(summary.adaptiveLegitRejectedShare()).as(title).isLessThan(0.03);
            assertThat(summary.falsePositiveMinutes()).as(title)
                    .isLessThan((long) (summary.legitMinutes() * 0.02));
        });
    }

    @Test
    void evaluationIsDeterministic() {
        assertThat(ReportBuilder.build(scenario(), sections()))
                .isEqualTo(ReportBuilder.build(scenario(), sections()));
    }

    @Test
    void jsonReportIsDeterministic() {
        String first = ReportJson.build(scenario(), sections());
        assertThat(first).isEqualTo(ReportJson.build(scenario(), sections()));
        assertThat(first).contains("\"sections\"").contains("\"adaptiveAttackServed\"");
    }
    private static Map<String, Summary> sections() {
        Map<String, Summary> sections = new LinkedHashMap<>();
        sections.put("Seed " + TUNING_SEED + " (tuning)", evaluate(TUNING_SEED));
        sections.put("Seed " + HOLDOUT_SEED + " (holdout)", evaluate(HOLDOUT_SEED));
        return sections;
    }

    private static Summary evaluate(long seed) {
        List<ClientDemand> demand = DemandGenerator.plan(Profiles.standard(), CLIENTS_PER_PROFILE, MINUTES, seed);
        Simulator simulator = new Simulator(PLAN, SCORING, LIMITS, new OverloadRule(OVERLOAD_PROPERTIES));
        return Evaluation.summarize(demand, simulator.run(Mode.STATIC, demand), simulator.run(Mode.ADAPTIVE, demand));
    }

    private static String scenario() {
        int profiles = Profiles.standard().size();
        return "Simulated " + MINUTES + " minutes of traffic for " + (profiles * CLIENTS_PER_PROFILE)
                + " clients (" + CLIENTS_PER_PROFILE + " for each of " + profiles + " profiles) on a plan of "
                + PLAN.requestsPerMinute() + " requests per minute with burst " + PLAN.burst()
                + ". Seeds " + TUNING_SEED + " (used for tuning) and " + HOLDOUT_SEED + " (holdout, never tuned on).\n\n"
                + "Scorer: alpha " + SCORING.alpha() + ", warm-up " + SCORING.warmupObservations()
                + " minutes, z ramp " + SCORING.zLow() + " to " + SCORING.zHigh()
                + ", relative deviation floor " + SCORING.relativeStdFloor()
                + ", freeze at score " + SCORING.freezeThreshold() + " for at most " + SCORING.maxFrozenStreak()
                + " minutes. Limits: activation " + LIMITS.activationThreshold() + ", minimum factor "
                + LIMITS.minFactor() + ", recovery " + LIMITS.recoveryPerMinute() + " per minute. "
                + "Sustained overload: demand of at least " + OVERLOAD_PROPERTIES.multiplier()
                + " times the plan for " + OVERLOAD_PROPERTIES.minutes() + " consecutive minutes forces the score to 1.";
    }

    private static void writeJson(String json) throws IOException {
        String configured = System.getProperty("evaluation.output");
        String markdown = configured != null ? configured : "target/evaluation-report.md";
        Path output = Path.of(markdown.endsWith(".md")
                ? markdown.substring(0, markdown.length() - 3) + ".json"
                : markdown + ".json");
        Path parent = output.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(output, json);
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
