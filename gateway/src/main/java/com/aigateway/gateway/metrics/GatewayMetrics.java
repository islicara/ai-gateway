package com.aigateway.gateway.metrics;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
public class GatewayMetrics {

    public static final String NO_PLAN = "none";

    private final MeterRegistry registry;

    public GatewayMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void requestCompleted(String plan, int status, long durationNanos) {
        Timer.builder("gateway.requests")
                .description("Requests handled by the gateway")
                .tag("plan", plan)
                .tag("status_class", statusClass(status))
                .publishPercentileHistogram()
                .register(registry)
                .record(durationNanos, TimeUnit.NANOSECONDS);
    }

    public void authRejected(String reason) {
        registry.counter("gateway.auth.rejections", "reason", reason).increment();
    }

    public void rateLimitDecision(String plan, String result) {
        registry.counter("gateway.ratelimit.decisions", "plan", plan, "result", result).increment();
    }

    public void statsDropped() {
        registry.counter("gateway.stats.dropped").increment();
    }

    public void upstreamFailed() {
        registry.counter("gateway.upstream.failures").increment();
    }

    public void circuitRejected() {
        registry.counter("gateway.upstream.circuit.rejections").increment();
    }

    public void redisFallback(String component) {
        registry.counter("gateway.redis.fallbacks", "component", component).increment();
    }

    static String statusClass(int status) {
        return status >= 100 && status < 600 ? (status / 100) + "xx" : "unknown";
    }
}
