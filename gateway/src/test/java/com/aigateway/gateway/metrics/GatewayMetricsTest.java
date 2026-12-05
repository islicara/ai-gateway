package com.aigateway.gateway.metrics;

import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class GatewayMetricsTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final GatewayMetrics metrics = new GatewayMetrics(registry);

    @Test
    void recordsRequestTimerWithPlanAndStatusClass() {
        metrics.requestCompleted("pro", 503, 2_000_000);

        Timer timer = registry.get("gateway.requests").tag("plan", "pro").tag("status_class", "5xx").timer();
        assertThat(timer.count()).isEqualTo(1);
        assertThat(timer.totalTime(TimeUnit.MILLISECONDS)).isCloseTo(2.0, within(0.001));
    }

    @Test
    void mapsStatusCodesToClasses() {
        assertThat(GatewayMetrics.statusClass(200)).isEqualTo("2xx");
        assertThat(GatewayMetrics.statusClass(429)).isEqualTo("4xx");
        assertThat(GatewayMetrics.statusClass(502)).isEqualTo("5xx");
        assertThat(GatewayMetrics.statusClass(0)).isEqualTo("unknown");
        assertThat(GatewayMetrics.statusClass(700)).isEqualTo("unknown");
    }

    @Test
    void countsAuthRejectionsByReason() {
        metrics.authRejected("missing_api_key");
        metrics.authRejected("missing_api_key");
        metrics.authRejected("invalid_api_key");

        assertThat(registry.get("gateway.auth.rejections").tag("reason", "missing_api_key").counter().count()).isEqualTo(2.0);
        assertThat(registry.get("gateway.auth.rejections").tag("reason", "invalid_api_key").counter().count()).isEqualTo(1.0);
    }

    @Test
    void countsRateLimitDecisionsByPlanAndResult() {
        metrics.rateLimitDecision("free", "rejected");

        assertThat(registry.get("gateway.ratelimit.decisions")
                .tag("plan", "free").tag("result", "rejected").counter().count()).isEqualTo(1.0);
    }

    @Test
    void countsDroppedStatsRecords() {
        metrics.statsDropped();
        metrics.statsDropped();

        assertThat(registry.get("gateway.stats.dropped").counter().count()).isEqualTo(2.0);
    }
}
