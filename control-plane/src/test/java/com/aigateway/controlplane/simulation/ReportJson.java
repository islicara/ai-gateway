package com.aigateway.controlplane.simulation;

import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ReportJson {

    private ReportJson() {}

    public static String build(String scenario, Map<String, Summary> sections) {
        StringBuilder out = new StringBuilder();
        out.append("{\n  \"scenario\": ").append(quote(scenario)).append(",\n  \"sections\": [\n");
        int index = 0;
        for (Map.Entry<String, Summary> entry : sections.entrySet()) {
            if (index++ > 0) {
                out.append(",\n");
            }
            section(out, entry.getKey(), entry.getValue());
        }
        out.append("\n  ]\n}\n");
        return out.toString();
    }

    private static void section(StringBuilder out, String title, Summary summary) {
        out.append("    {\n      \"title\": ").append(quote(title)).append(",\n");
        out.append("      \"headline\": {\n");
        out.append("        \"staticAttackServed\": ").append(number(summary.staticAttackServedShare())).append(",\n");
        out.append("        \"adaptiveAttackServed\": ").append(number(summary.adaptiveAttackServedShare())).append(",\n");
        out.append("        \"staticLegitRejected\": ").append(number(summary.staticLegitRejectedShare())).append(",\n");
        out.append("        \"adaptiveLegitRejected\": ").append(number(summary.adaptiveLegitRejectedShare())).append(",\n");
        out.append("        \"falsePositiveMinutes\": ").append(summary.falsePositiveMinutes()).append(",\n");
        out.append("        \"legitMinutes\": ").append(summary.legitMinutes()).append(",\n");
        out.append("        \"recoveryMinutes\": ").append(summary.recoveryMinutes()).append("\n");
        out.append("      },\n      \"profiles\": [\n");
        List<ProfileResult> profiles = summary.profiles();
        for (int i = 0; i < profiles.size(); i++) {
            profile(out, profiles.get(i));
            out.append(i < profiles.size() - 1 ? ",\n" : "\n");
        }
        out.append("      ],\n      \"mistakeTriggers\": ").append(map(summary.mistakeTriggers()));
        out.append(",\n      \"recoveryTriggers\": ").append(map(summary.recoveryTriggers()));
        out.append("\n    }");
    }

    private static void profile(StringBuilder out, ProfileResult p) {
        double delay = p.meanDetectionDelay();
        out.append("        {");
        out.append("\"name\": ").append(quote(p.name()));
        out.append(", \"attacker\": ").append(p.attacker());
        out.append(", \"clients\": ").append(p.clients());
        out.append(", \"maliciousRequests\": ").append(p.maliciousRequests());
        out.append(", \"staticServed\": ").append(number(p.staticServedShare()));
        out.append(", \"adaptiveServed\": ").append(number(p.adaptiveServedShare()));
        out.append(", \"meanDetectionDelay\": ").append(Double.isNaN(delay) ? "null" : number(delay));
        out.append(", \"neverDetected\": ").append(p.neverDetected());
        out.append(", \"legitRequests\": ").append(p.legitRequests());
        out.append(", \"staticRejected\": ").append(number(p.staticRejectedShare()));
        out.append(", \"adaptiveRejected\": ").append(number(p.adaptiveRejectedShare()));
        out.append(", \"clientsRestricted\": ").append(p.clientsRestricted());
        out.append(", \"restrictedMinutes\": ").append(p.restrictedMinutes());
        out.append(", \"falsePositiveMinutes\": ").append(p.falsePositiveMinutes());
        out.append(", \"recoveryMinutes\": ").append(p.recoveryMinutes());
        out.append("}");
    }

    private static String map(Map<String, Long> values) {
        StringBuilder out = new StringBuilder("{");
        int index = 0;
        for (Map.Entry<String, Long> entry : values.entrySet()) {
            if (index++ > 0) {
                out.append(", ");
            }
            out.append(quote(entry.getKey())).append(": ").append(entry.getValue());
        }
        return out.append("}").toString();
    }

    private static String number(double value) {
        return String.format(Locale.ROOT, "%.6f", value);
    }

    private static String quote(String value) {
        StringBuilder out = new StringBuilder("\"");
        for (char c : value.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> out.append(c);
            }
        }
        return out.append("\"").toString();
    }
}