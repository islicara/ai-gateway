package com.aigateway.controlplane.scoring;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/admin/clients/{id}/score")
public class ScoringAdminController {

    private final AnomalyScoringService service;

    public ScoringAdminController(AnomalyScoringService service) {
        this.service = service;
    }

    @PostMapping
    public ScoreOutcome score(@PathVariable UUID id, @RequestParam(required = false) Long minute) {
        return service.scoreMinute(id, minute);
    }
}
