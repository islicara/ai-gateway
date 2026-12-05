package com.aigateway.gateway.stats;

import com.aigateway.gateway.auth.ClientIdentity;
import com.aigateway.gateway.http.RequestIds;
import com.aigateway.gateway.metrics.GatewayMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.Duration;

@Component
public class TrafficStatsFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(TrafficStatsFilter.class);
    private static final Duration RECORD_TIMEOUT = Duration.ofMillis(500);
    private static final int MAX_PATH_LENGTH = 256;

    private final GatewayMetrics metrics;
    private final TrafficStatsRecorder recorder;

    public TrafficStatsFilter(GatewayMetrics metrics, TrafficStatsRecorder recorder) {
        this.metrics = metrics;
        this.recorder = recorder;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ClientIdentity identity = exchange.getAttribute(ClientIdentity.ATTRIBUTE);
        if (identity == null) {
            return chain.filter(exchange);
        }

        long start = System.nanoTime();
        String rawPath = exchange.getRequest().getURI().getRawPath();
        String path = rawPath.length() > MAX_PATH_LENGTH ? rawPath.substring(0, MAX_PATH_LENGTH) : rawPath;

        return chain.filter(exchange).doFinally(signal -> {
            HttpStatusCode status = exchange.getResponse().getStatusCode();
            long latencyMillis = (System.nanoTime() - start) / 1_000_000;
            recorder.record(identity.clientId(), path, status == null ? 0 : status.value(), latencyMillis)
                    .timeout(RECORD_TIMEOUT)
                    .onErrorResume(ex -> {
                        metrics.statsDropped();
                        log.warn("traffic stats not recorded request_id={} client={} cause={}",
                                RequestIds.of(exchange), identity.clientId(), ex.toString());
                        return Mono.empty();
                    })
                    .subscribe();
        });
    }

    @Override
    public int getOrder() {
        return -95;
    }
}
