package com.aigateway.controlplane.stats;

import com.aigateway.controlplane.service.ClientService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/admin/clients/{id}/stats")
public class StatsAdminController {

    private final ClientService clients;
    private final TrafficStatsReader reader;

    public StatsAdminController(ClientService clients, TrafficStatsReader reader) {
        this.clients = clients;
        this.reader = reader;
    }

    @GetMapping
    public List<MinuteStats> recent(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "5") @Min(1) @Max(60) int minutes) {
        clients.getClient(id);
        return reader.recentMinutes(id, minutes);
    }
}
