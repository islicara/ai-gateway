package com.aigateway.controlplane.simulation;

import java.util.List;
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

    private double ratio(ToLongFunction<ProfileResult> part, ToLongFunction<ProfileResult> total) {
        long numerator = profiles.stream().mapToLong(part).sum();
        long denominator = profiles.stream().mapToLong(total).sum();
        return denominator == 0 ? 0.0 : (double) numerator / denominator;
    }
}
