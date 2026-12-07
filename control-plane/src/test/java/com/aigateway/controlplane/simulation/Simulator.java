package com.aigateway.controlplane.simulation;

import com.aigateway.controlplane.limits.AdaptiveLimitProperties;
import com.aigateway.controlplane.limits.LimitDecision;
import com.aigateway.controlplane.limits.LimitPolicy;
import com.aigateway.controlplane.scoring.AnomalyScorer;
import com.aigateway.controlplane.scoring.Baseline;
import com.aigateway.controlplane.scoring.Feature;
import com.aigateway.controlplane.scoring.FeatureVector;
import com.aigateway.controlplane.scoring.OverloadRule;
import com.aigateway.controlplane.scoring.ScoringProperties;
import com.aigateway.controlplane.scoring.ScoringResult;
import com.aigateway.controlplane.stats.MinuteStats;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class Simulator {

    public static final double MATERIAL_FACTOR = 0.5;
    public static final String NONE = "none";
    public static final String OVERLOAD = "overload";

    private final PlanLimits plan;
    private final ScoringProperties scoring;
    private final AdaptiveLimitProperties limits;
    private final OverloadRule overload;

    public Simulator(PlanLimits plan, ScoringProperties scoring, AdaptiveLimitProperties limits,
                     OverloadRule overload) {
        this.plan = plan;
        this.scoring = scoring;
        this.limits = limits;
        this.overload = overload;
    }

    public RunResult run(Mode mode, List<ClientDemand> demand) {
        AnomalyScorer scorer = new AnomalyScorer(scoring);
        LimitPolicy policy = new LimitPolicy(limits);
        List<ClientRun> runs = new ArrayList<>();
        for (ClientDemand client : demand) {
            runs.add(runClient(mode, client, scorer, policy));
        }
        return new RunResult(mode, runs);
    }

    private ClientRun runClient(Mode mode, ClientDemand client, AnomalyScorer scorer, LimitPolicy policy) {
        TokenBucket bucket = new TokenBucket();
        Baseline baseline = Baseline.empty();
        Double factor = null;
        int requestsPerMinute = plan.requestsPerMinute();
        int burst = plan.burst();
        List<Long> history = new ArrayList<>();
        List<ClientMinute> minutes = new ArrayList<>();

        for (int minute = 0; minute < client.minutes().size(); minute++) {
            MinuteDemand demand = client.minutes().get(minute);
            int served = 0;
            int rejected = 0;
            int clientErrors = 0;
            for (Request request : demand.requests()) {
                if (bucket.tryAcquire(minute * 60.0 + request.second(), requestsPerMinute, burst)) {
                    served++;
                    if (request.errorIfServed()) {
                        clientErrors++;
                    }
                } else {
                    rejected++;
                }
            }

            boolean restricted = factor != null && factor <= MATERIAL_FACTOR;
            double appliedFactor = factor == null ? 1.0 : factor;
            String dominant = NONE;
            history.add((long) demand.requests().size());

            if (mode == Mode.ADAPTIVE) {
                MinuteStats stats = new MinuteStats(minute, "", demand.requests().size(), clientErrors, 0,
                        rejected, 0, demand.distinctPaths());
                boolean overloaded = overload.sustained(history, plan.requestsPerMinute());
                ScoringResult result = scorer.score(FeatureVector.from(stats), baseline, overloaded);
                baseline = result.updatedBaseline();
                dominant = result.overloaded() ? OVERLOAD : dominantFeature(result);
                LimitDecision decision = policy.decide(plan.requestsPerMinute(), plan.burst(), result.score(), factor);
                factor = decision.restricted() ? decision.factor() : null;
                requestsPerMinute = decision.rpm();
                burst = decision.burst();
            }

            minutes.add(new ClientMinute(demand.requests().size(), served, rejected, clientErrors, restricted,
                    appliedFactor, dominant));
        }
        return new ClientRun(client, minutes);
    }

    private String dominantFeature(ScoringResult result) {
        if (result.score() < limits.activationThreshold()) {
            return NONE;
        }
        Feature best = null;
        double bestContribution = -1;
        for (Map.Entry<Feature, ScoringResult.FeatureScore> entry : result.features().entrySet()) {
            double contribution = entry.getKey().weight() * entry.getValue().score();
            if (contribution > bestContribution) {
                best = entry.getKey();
                bestContribution = contribution;
            }
        }
        return best == null ? NONE : best.key();
    }
}
