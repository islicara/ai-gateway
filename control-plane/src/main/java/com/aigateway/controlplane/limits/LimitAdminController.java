package com.aigateway.controlplane.limits;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/admin/clients/{id}/limit")
public class LimitAdminController {

    private final AdaptiveLimitService service;

    public LimitAdminController(AdaptiveLimitService service) {
        this.service = service;
    }

    @GetMapping
    public LimitView current(@PathVariable UUID id) {
        return service.view(id, null);
    }

    @PostMapping("/refresh")
    public LimitView refresh(@PathVariable UUID id, @RequestParam(required = false) Long minute) {
        AdaptiveLimitService.Action action = service.update(id, minute);
        return service.view(id, action);
    }
}
