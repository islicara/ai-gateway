package com.aigateway.controlplane.limits;

import java.util.List;
import java.util.UUID;

public interface ScoreHistoryStore {

    void record(UUID clientId, ScoreEntry entry);

    List<ScoreEntry> recent(UUID clientId, long fromMinute, long toMinute);
}
