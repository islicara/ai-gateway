package com.aigateway.gateway.metrics;

import com.aigateway.gateway.auth.ClientIdentity;
import com.aigateway.gateway.filter.RequestLoggingFilter;
import com.aigateway.gateway.ratelimit.ClientRateLimiter;
import com.aigateway.gateway.ratelimit.RateLimitFilter;
import com.aigateway.gateway.stats.TrafficStatsFilter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;

class FilterMetricsTest {

    private static final ClientIdentity IDENTITY = new ClientIdentity("client-1", "free", 60, 10);

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final GatewayMetrics metrics = new GatewayMetrics(registry);

    @Test
    void rateLimitFilterCountsAllowedRejectedAndFailOpenDecisions() {
        runRateLimit(Mono.just(new ClientRateLimiter.Decision(true, 5, 0, false)));
        runRateLimit(Mono.just(new ClientRateLimiter.Decision(false, 0, 1000, false)));
        runRateLimit(Mono.error(new IllegalStateException("redis down")));

        assertThat(decisions("allowed")).isEqualTo(1.0);
        assertThat(decisions("rejected")).isEqualTo(1.0);
        assertThat(decisions("fail_open")).isEqualTo(1.0);
    }

    @Test
    void statsFilterCountsDroppedRecords() {
        TrafficStatsFilter filter = new TrafficStatsFilter(metrics, (clientId, path, status, latency) ->
                Mono.error(new IllegalStateException("redis down")));

        filter.filter(authenticatedExchange(), ex -> Mono.empty()).block();

        assertThat(registry.get("gateway.stats.dropped").counter().count()).isEqualTo(1.0);
    }

    @Test
    void loggingFilterRecordsTimerForAuthenticatedRequestAndSetsRequestId() {
        RequestLoggingFilter filter = new RequestLoggingFilter(metrics);
        MockServerWebExchange exchange = authenticatedExchange();

        filter.filter(exchange, ex -> {
            ex.getResponse().setStatusCode(HttpStatus.OK);
            return Mono.empty();
        }).block();

        assertThat(registry.get("gateway.requests").tag("plan", "free").tag("status_class", "2xx").timer().count())
                .isEqualTo(1);
        assertThat(exchange.getResponse().getHeaders().getFirst("X-Request-Id")).isNotBlank();
    }

    @Test
    void loggingFilterRecordsUnauthenticatedRequestsUnderNoPlan() {
        RequestLoggingFilter filter = new RequestLoggingFilter(metrics);
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/orders").build());

        filter.filter(exchange, ex -> {
            ex.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
            return Mono.empty();
        }).block();

        assertThat(registry.get("gateway.requests").tag("plan", "none").tag("status_class", "4xx").timer().count())
                .isEqualTo(1);
    }

    private void runRateLimit(Mono<ClientRateLimiter.Decision> result) {
        RateLimitFilter filter = new RateLimitFilter(metrics, (clientId, rpm, burst) -> result);
        filter.filter(authenticatedExchange(), ex -> Mono.empty()).block();
    }

    private double decisions(String result) {
        return registry.get("gateway.ratelimit.decisions")
                .tag("plan", "free").tag("result", result).counter().count();
    }

    private static MockServerWebExchange authenticatedExchange() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/orders").build());
        exchange.getAttributes().put(ClientIdentity.ATTRIBUTE, IDENTITY);
        return exchange;
    }
}
