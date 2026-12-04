package com.aigateway.gateway.stats;

import reactor.core.publisher.Mono;

public interface TrafficStatsRecorder {

    Mono<Void> record(String clientId, String path, int status, long latencyMillis);
}
