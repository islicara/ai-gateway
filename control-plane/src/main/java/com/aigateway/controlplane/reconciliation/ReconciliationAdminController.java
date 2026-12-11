package com.aigateway.controlplane.reconciliation;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/reconcile")
public class ReconciliationAdminController {

    private final KeyReconciler reconciler;

    public ReconciliationAdminController(KeyReconciler reconciler) {
        this.reconciler = reconciler;
    }

    @PostMapping
    public ReconciliationReport reconcile() {
        return reconciler.reconcile();
    }
}
