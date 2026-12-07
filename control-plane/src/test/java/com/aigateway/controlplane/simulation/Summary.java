package com.aigateway.controlplane.simulation;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.ToLongFunction;

public record Summary(List<ProfileResult> profiles) {

    public ProfileResult profile(String name) {
        return profiles.stream().filter(profile -> profile.name().equals(name)).findFirst().orElseThrow();
    }

    public double staticAttackServedShare() {
        return ratio(ProfileResult::staticMaliciousServed, ProfileResult::maliciousRequests);
    }

    public double adaptiveAttackServedShare() {
        return ratio(ProfileResult::adaptiveMaliciousServed, ProfileResult::maliciousRequests);
    }

    public double staticLegitRejectedShare() {
        return ratio(ProfileResult::staticLegitRejected, ProfileResult::legitRequests);
    }

    public double adaptiveLegitRejectedShare() {
        return ratio(ProfileResult::adaptiveLegitRejected, ProfileResult::legitRequests);
    }

    public long falsePositiveMinutes() {
        return profiles.stream().mapToLong(ProfileResult::falsePositiveMinutes).sum();
    }

    public long recoveryMinutes() {
        return profiles.stream().mapToLong(ProfileResult::recoveryMinutes).sum();
    }

    public long legitMinutes() {
        return profiles.stream().mapToLong(ProfileResult::legitMinutes).sum();
    }

    public Map<String, Long> mistakeTriggers() {
        return merge(ProfileResult::mistakeTriggers);
    }

    public Map<String, Long> recoveryTriggers() {
        return merge(ProfileResult::recoveryTriggers);
    }

    private Map<String, Long> merge(Function<ProfileResult, Map<String, Long>> selector) {
        Map<String, Long> merged = new TreeMap<>();
        for (ProfileResult profile : profiles) {
            selector.apply(profile).forEach((key, value) -> merged.merge(key, value, Long::sum));
        }
        return merged;
    }

    private double ratio(ToLongFunction<ProfileResult> part, ToLongFunction<ProfileResult> total) {
        long numerator = profiles.stream().mapToLong(part).sum();
        long denominator = profiles.stream().mapToLong(total).sum();
        return denominator == 0 ? 0.0 : (double) numerator / denominator;
    }
}
