package com.aigateway.controlplane.scoring;

import java.util.UUID;

public interface BaselineStore {

    Baseline load(UUID clientId);

    void save(UUID clientId, Baseline baseline);
}
