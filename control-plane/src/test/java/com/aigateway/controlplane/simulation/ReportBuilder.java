package com.aigateway.controlplane.simulation;

import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

public final class ReportBuilder {

    private static final String NOTES = """
            ## Definitions

            - Attack requests served: share of requests in malicious minutes that reached the upstream.
            - Legitimate requests rejected: share of requests in legitimate minutes that received 429.
            - Materially restricted: the client's effective limit is at most half of its plan.
            - Restricted by mistake: a legitimate minute, before the client's first malicious minute (or for a client that never attacks), in which the client was materially restricted.
            - Recovery: legitimate minutes after a client's attack began in which it was still materially restricted.
            - Detection delay: minutes from the first malicious minute until the first malicious minute in which the client was materially restricted. 1.0 means the second malicious minute, the earliest possible with per-minute scoring.
            - Dominant feature: the feature with the largest weighted contribution to the score that produced the restriction ("none" means the score was below the activation threshold).
            - Static limiter: plan limits only. Adaptive limiter: the real scorer and limit policy from the control plane; the token bucket is a Java mirror of the gateway script.
            - The traffic is synthetic and demand does not react to limits.
            """;

    private ReportBuilder() {}

    public static String build(String scenario, Map<String, Summary> sections) {
        StringBuilder out = new StringBuilder();
        out.append("# Evaluation results\n\n").append(scenario).append("\n\n");
        sections.forEach((title, summary) -> section(out, title, summary));
        out.append(NOTES);
        return out.toString();
    }

    private static void section(StringBuilder out, String title, Summary summary) {
        out.append("## ").append(title).append("\n\n");

        out.append("### Headline\n\n");
        out.append("| Metric | Static limiter | Adaptive limiter |\n");
        out.append("|---|---|---|\n");
        out.append(row("Attack requests served",
                percent(summary.staticAttackServedShare()), percent(summary.adaptiveAttackServedShare())));
        out.append(row("Legitimate requests rejected",
                percent(summary.staticLegitRejectedShare()), percent(summary.adaptiveLegitRejectedShare())));
        out.append(row("Legitimate client-minutes restricted by mistake", "n/a",
                summary.falsePositiveMinutes() + " of " + summary.legitMinutes() + " ("
                        + percent(summary.legitMinutes() == 0 ? 0.0
                        : (double) summary.falsePositiveMinutes() / summary.legitMinutes()) + ")"));
        out.append(row("Restricted minutes after an attack ended (recovery)", "n/a",
                String.valueOf(summary.recoveryMinutes())));

        out.append("\n### Attacker profiles\n\n");
        out.append("| Profile | Attack requests | Served (static) | Served (adaptive) | Mean detection delay "
                + "| Clients never detected | Restricted before attack | Restricted after attack |\n");
        out.append("|---|---|---|---|---|---|---|---|\n");
        for (ProfileResult profile : summary.profiles()) {
            if (!profile.attacker()) {
                continue;
            }
            double delay = profile.meanDetectionDelay();
            out.append(String.format(Locale.ROOT, "| %s | %d | %s | %s | %s | %d of %d | %d | %d |%n",
                    profile.name(), profile.maliciousRequests(),
                    percent(profile.staticServedShare()), percent(profile.adaptiveServedShare()),
                    Double.isNaN(delay) ? "never" : String.format(Locale.ROOT, "%.1f min", delay),
                    profile.neverDetected(), profile.clients(),
                    profile.falsePositiveMinutes(), profile.recoveryMinutes()));
        }

        out.append("\n### Legitimate profiles\n\n");
        out.append("| Profile | Requests | Rejected (static) | Rejected (adaptive) "
                + "| Clients restricted at least once | Restricted minutes |\n");
        out.append("|---|---|---|---|---|---|\n");
        for (ProfileResult profile : summary.profiles()) {
            if (profile.attacker()) {
                continue;
            }
            out.append(String.format(Locale.ROOT, "| %s | %d | %s | %s | %d of %d | %d |%n",
                    profile.name(), profile.legitRequests(),
                    percent(profile.staticRejectedShare()), percent(profile.adaptiveRejectedShare()),
                    profile.clientsRestricted(), profile.clients(), profile.restrictedMinutes()));
        }

        Map<String, Long> mistakes = summary.mistakeTriggers();
        Map<String, Long> recovery = summary.recoveryTriggers();
        TreeSet<String> features = new TreeSet<>(mistakes.keySet());
        features.addAll(recovery.keySet());
        out.append("\n### What restricted legitimate clients\n\n");
        out.append("| Dominant feature | Restricted by mistake (minutes) | Recovery (minutes) |\n");
        out.append("|---|---|---|\n");
        for (String feature : features) {
            out.append(String.format(Locale.ROOT, "| %s | %d | %d |%n",
                    feature, mistakes.getOrDefault(feature, 0L), recovery.getOrDefault(feature, 0L)));
        }
        out.append("\n");
    }

    private static String row(String metric, String staticValue, String adaptiveValue) {
        return "| " + metric + " | " + staticValue + " | " + adaptiveValue + " |\n";
    }

    private static String percent(double value) {
        return String.format(Locale.ROOT, "%.1f%%", value * 100);
    }
}
