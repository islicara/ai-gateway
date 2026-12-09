package com.aigateway.gateway.ratelimit;

import com.aigateway.gateway.auth.ClientIdentity;
import com.aigateway.gateway.metrics.GatewayMetrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;

class FallbackOutcomeMetricsTest {

    private static final ClientIdentity IDENTITY = new ClientIdentity("client-1", "free", 60, 10);

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final GatewayMetrics metrics = new GatewayMetrics(registry);

    private MockServerWebExchange run(ClientRateLimiter.Decision decision) {
        RateLimitFilter filter = new RateLimitFilter(metrics, (clientId, rpm, burst) -> Mono.just(decision));
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/orders").build());
        exchange.getAttributes().put(ClientIdentity.ATTRIBUTE, IDENTITY);
        filter.filter(exchange, ex -> Mono.empty()).block();
        return exchange;
    }

    private double decisions(String result) {
        return registry.get("gateway.ratelimit.decisions")
                .tag("plan", "free").tag("result", result).counter().count();
    }

    @Test
    void fallbackDecisionsAreCountedSeparatelyFromFailOpen() {
        run(new ClientRateLimiter.Decision(true, 2, 0, 600, true));
        run(new ClientRateLimiter.Decision(false, 0, 5000, 600, true));
        run(ClientRateLimiter.Decision.failOpen());

        assertThat(decisions("fallback_allowed")).isEqualTo(1.0);
        assertThat(decisions("fallback_rejected")).isEqualTo(1.0);
        assertThat(decisions("fail_open")).isEqualTo(1.0);
    }

    @Test
    void fallbackRejectionsAnswerWithTooManyRequestsAndRetryAfter() {
        MockServerWebExchange exchange = run(new ClientRateLimiter.Decision(false, 0, 4200, 60, true));

        assertThat(exchange.getResponse().getStatusCode().value()).isEqualTo(429);
        assertThat(exchange.getResponse().getHeaders().getFirst("Retry-After")).isEqualTo("5");
        assertThat(exchange.getResponse().getHeaders().getFirst("X-RateLimit-Limit")).isNull();
    }
}
