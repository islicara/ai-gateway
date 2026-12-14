package com.aigateway.controlplane.api;

import com.aigateway.controlplane.api.AdminDtos.PlanResponse;
import com.aigateway.controlplane.service.ClientService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/admin/plans")
public class PlanAdminController {

    private final ClientService service;

    public PlanAdminController(ClientService service) {
        this.service = service;
    }

    @GetMapping
    public List<PlanResponse> list() {
        return service.listPlans().stream()
                .map(plan -> new PlanResponse(plan.getName(), plan.getRequestsPerMinute(), plan.getBurst()))
                .toList();
    }
}
