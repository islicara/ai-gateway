package com.aigateway.gateway.ratelimit;

import com.aigateway.gateway.auth.ClientIdentity;
import com.aigateway.gateway.metrics.GatewayMetrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitFilterTest {

    private static final ClientIdentity IDENTITY = new ClientIdentity("client-1", "free", 60, 10);

    @Test
    void forwardsAllowedRequestWithRateLimitHeaders() {
        RateLimitFilter filter = new RateLimitFilter(new GatewayMetrics(new SimpleMeterRegistry()), (clientId, rpm, burst) ->
                Mono.just(new ClientRateLimiter.Decision(true, 9, 0, false)));
        MockServerWebExchange exchange = exchangeWithIdentity();
        AtomicBoolean forwarded = new AtomicBoolean();

        filter.filter(exchange, ex -> {
            forwarded.set(true);
            return Mono.empty();
        }).block();

        assertThat(forwarded).isTrue();
        assertThat(exchange.getResponse().getHeaders().getFirst("X-RateLimit-Limit")).isEqualTo("60");
        assertThat(exchange.getResponse().getHeaders().getFirst("X-RateLimit-Remaining")).isEqualTo("9");
    }

    @Test
    void rejectsWhenLimitExceeded() {
        RateLimitFilter filter = new RateLimitFilter(new GatewayMetrics(new SimpleMeterRegistry()), (clientId, rpm, burst) ->
                Mono.just(new ClientRateLimiter.Decision(false, 0, 2500, false)));
        MockServerWebExchange exchange = exchangeWithIdentity();
        AtomicBoolean forwarded = new AtomicBoolean();

        filter.filter(exchange, ex -> {
            forwarded.set(true);
            return Mono.empty();
        }).block();

        assertThat(forwarded).isFalse();
        assertThat(exchange.getResponse().getStatusCode().value()).isEqualTo(429);
        assertThat(exchange.getResponse().getHeaders().getFirst("Retry-After")).isEqualTo("3");
        assertThat(exchange.getResponse().getHeaders().getFirst("X-RateLimit-Remaining")).isEqualTo("0");
    }

    @Test
    void failsOpenWhenLimiterErrors() {
        RateLimitFilter filter = new RateLimitFilter(new GatewayMetrics(new SimpleMeterRegistry()), (clientId, rpm, burst) ->
                Mono.error(new IllegalStateException("redis down")));
        MockServerWebExchange exchange = exchangeWithIdentity();
        AtomicBoolean forwarded = new AtomicBoolean();

        filter.filter(exchange, ex -> {
            forwarded.set(true);
            return Mono.empty();
        }).block();

        assertThat(forwarded).isTrue();
        assertThat(exchange.getResponse().getHeaders().getFirst("X-RateLimit-Limit")).isNull();
    }

    @Test
    void skipsLimiterWhenNoIdentity() {
        AtomicBoolean limiterCalled = new AtomicBoolean();
        RateLimitFilter filter = new RateLimitFilter(new GatewayMetrics(new SimpleMeterRegistry()), (clientId, rpm, burst) -> {
            limiterCalled.set(true);
            return Mono.just(new ClientRateLimiter.Decision(true, 1, 0, false));
        });
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/orders").build());
        AtomicBoolean forwarded = new AtomicBoolean();

        filter.filter(exchange, ex -> {
            forwarded.set(true);
            return Mono.empty();
        }).block();

        assertThat(forwarded).isTrue();
        assertThat(limiterCalled).isFalse();
    }

    private static MockServerWebExchange exchangeWithIdentity() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/orders").build());
        exchange.getAttributes().put(ClientIdentity.ATTRIBUTE, IDENTITY);
        return exchange;
    }
}
