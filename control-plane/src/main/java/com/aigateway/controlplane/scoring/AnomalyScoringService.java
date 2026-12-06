package com.aigateway.controlplane.scoring;

import com.aigateway.controlplane.service.ClientService;
import com.aigateway.controlplane.stats.TrafficStatsReader;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class AnomalyScoringService {

    private final ClientService clients;
    private final TrafficStatsReader reader;
    private final BaselineStore store;
    private final AnomalyScorer scorer;
    private final Clock clock;

    public AnomalyScoringService(ClientService clients, TrafficStatsReader reader, BaselineStore store,
                                 AnomalyScorer scorer, Clock clock) {
        this.clients = clients;
        this.reader = reader;
        this.store = store;
        this.scorer = scorer;
        this.clock = clock;
    }

    public ScoreOutcome scoreMinute(UUID clientId, Long requestedMinute) {
        clients.getClient(clientId);

        long currentMinute = clock.instant().getEpochSecond() / 60;
        long minute = requestedMinute == null ? currentMinute - 1 : requestedMinute;
        if (minute >= currentMinute) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only completed minutes can be scored");
        }

        Baseline baseline = store.load(clientId);
        if (baseline.lastMinute() >= minute) {
            return new ScoreOutcome(clientId, baseline.lastMinute(), true, baseline.lastScore(),
                    null, null, baseline.observations(), Map.of());
        }

        FeatureVector observation = FeatureVector.from(reader.readMinute(clientId, minute));
        ScoringResult result = scorer.score(observation, baseline);
        Baseline updated = result.updatedBaseline().processed(minute, result.score());
        store.save(clientId, updated);

        Map<String, ScoringResult.FeatureScore> features = new LinkedHashMap<>();
        result.features().forEach((feature, detail) -> features.put(feature.key(), detail));

        return new ScoreOutcome(clientId, minute, false, result.score(), result.warmingUp(), result.frozen(),
                updated.observations(), features);
    }
}
