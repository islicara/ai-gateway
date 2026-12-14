package com.aigateway.controlplane.limits;

import com.aigateway.controlplane.domain.Plan;
import com.aigateway.controlplane.scoring.AnomalyScoringService;
import com.aigateway.controlplane.scoring.ScoreOutcome;
import com.aigateway.controlplane.service.ClientService;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

@Service
public class AdaptiveLimitService {

    public enum Action { UNCHANGED, TIGHTENED, HELD, RELAXED, CLEARED }

    private final ClientService clients;
    private final AnomalyScoringService scoring;
    private final LimitStore store;
    private final ScoreHistoryStore history;
    private final LimitPolicy policy;
    private final AdaptiveLimitProperties properties;
    private final Clock clock;
    private final MeterRegistry registry;

    public AdaptiveLimitService(ClientService clients, AnomalyScoringService scoring, LimitStore store,
                                ScoreHistoryStore history, LimitPolicy policy, AdaptiveLimitProperties properties,
                                Clock clock, MeterRegistry registry) {
        this.clients = clients;
        this.scoring = scoring;
        this.store = store;
        this.history = history;
        this.policy = policy;
        this.properties = properties;
        this.clock = clock;
        this.registry = registry;
    }

    public Action update(UUID clientId, Long minute) {
        ScoreOutcome outcome = scoring.scoreMinute(clientId, minute);
        Optional<StoredLimit> previous = store.load(clientId);

        if (previous.isPresent() && previous.get().minute() >= outcome.minute()) {
            return Action.UNCHANGED;
        }

        Plan plan = clients.getClient(clientId).getPlan();
        Double previousFactor = previous.map(StoredLimit::factor).orElse(null);
        LimitDecision decision = policy.decide(plan.getRequestsPerMinute(), plan.getBurst(),
                outcome.score(), previousFactor);

        if (!outcome.alreadyProcessed()) {
            history.record(clientId, new ScoreEntry(outcome.minute(), outcome.score(),
                    Boolean.TRUE.equals(outcome.warmingUp()), Boolean.TRUE.equals(outcome.baselineFrozen()),
                    outcome.overloaded(), decision.factor()));
        }

        if (!decision.restricted()) {
            if (previous.isEmpty()) {
                return Action.UNCHANGED;
            }
            store.delete(clientId);
            return recorded(Action.CLEARED);
        }

        store.save(clientId,
                new StoredLimit(decision.rpm(), decision.burst(), decision.factor(), outcome.score(),
                        outcome.minute(), clock.instant().getEpochSecond()),
                Duration.ofSeconds(properties.ttlSeconds()));

        if (previous.isEmpty() || decision.factor() < previous.get().factor()) {
            return recorded(Action.TIGHTENED);
        }
        if (decision.factor() > previous.get().factor()) {
            return recorded(Action.RELAXED);
        }
        return recorded(Action.HELD);
    }

    public LimitView view(UUID clientId, Action action) {
        Plan plan = clients.getClient(clientId).getPlan();
        String actionName = action == null ? null : action.name();
        Optional<StoredLimit> stored = store.load(clientId);
        if (stored.isEmpty()) {
            return new LimitView(clientId, plan.getRequestsPerMinute(), plan.getBurst(),
                    plan.getRequestsPerMinute(), plan.getBurst(), 1.0, false, null, null, actionName);
        }
        StoredLimit limit = stored.get();
        return new LimitView(clientId, plan.getRequestsPerMinute(), plan.getBurst(),
                limit.rpm(), limit.burst(), limit.factor(), true, limit.score(), limit.minute(), actionName);
    }

    private Action recorded(Action action) {
        registry.counter("controlplane.limit.adjustments", "action", action.name().toLowerCase()).increment();
        return action;
    }
}
