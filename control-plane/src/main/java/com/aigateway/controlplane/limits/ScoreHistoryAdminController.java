package com.aigateway.controlplane.limits;

import com.aigateway.controlplane.service.ClientService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/admin/clients/{id}/score-history")
public class ScoreHistoryAdminController {

    private final ClientService clients;
    private final ScoreHistoryStore history;
    private final Clock clock;

    public ScoreHistoryAdminController(ClientService clients, ScoreHistoryStore history, Clock clock) {
        this.clients = clients;
        this.history = history;
        this.clock = clock;
    }

    @GetMapping
    public List<ScoreEntry> recent(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "60") @Min(1) @Max(180) int minutes) {
        clients.getClient(id);
        long currentMinute = clock.instant().getEpochSecond() / 60;
        return history.recent(id, currentMinute - minutes + 1, currentMinute);
    }
}
