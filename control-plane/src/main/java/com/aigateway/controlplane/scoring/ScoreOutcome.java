package com.aigateway.controlplane.scoring;

import java.util.Map;
import java.util.UUID;

public record ScoreOutcome(
        UUID clientId,
        long minute,
        boolean alreadyProcessed,
        double score,
        Boolean warmingUp,
        Boolean baselineFrozen,
        boolean overloaded,
        long observations,
        Map<String, ScoringResult.FeatureScore> features) {
}
