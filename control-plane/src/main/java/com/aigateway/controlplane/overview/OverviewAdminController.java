package com.aigateway.controlplane.overview;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/overview")
public class OverviewAdminController {

    private final OverviewService service;

    public OverviewAdminController(OverviewService service) {
        this.service = service;
    }

    @GetMapping
    public OverviewResponse overview() {
        return service.overview();
    }
}
