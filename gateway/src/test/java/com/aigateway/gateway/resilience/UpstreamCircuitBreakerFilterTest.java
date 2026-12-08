package com.aigateway.gateway.resilience;

import com.aigateway.gateway.metrics.GatewayMetrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

class UpstreamCircuitBreakerFilterTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final GatewayMetrics metrics = new GatewayMetrics(registry);
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-08T10:00:00Z"));
    private final CircuitBreaker breaker = new CircuitBreaker(4, 2, 0.5, Duration.ofSeconds(10), 1, clock);
    private final UpstreamCircuitBreakerFilter filter = new UpstreamCircuitBreakerFilter(breaker, metrics);

    private MockServerWebExchange run(GatewayFilterChain chain) {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/orders").build());
        filter.filter(exchange, chain).onErrorResume(error -> Mono.empty()).block();
        return exchange;
    }

    private static GatewayFilterChain respondingWith(HttpStatus status) {
        return exchange -> {
            exchange.getResponse().setStatusCode(status);
            return Mono.empty();
        };
    }

    @Test
    void forwardsRequestsAndKeepsTheCircuitClosedOnSuccess() {
        AtomicBoolean forwarded = new AtomicBoolean();

        run(exchange -> {
            forwarded.set(true);
            exchange.getResponse().setStatusCode(HttpStatus.OK);
            return Mono.empty();
        });

        assertThat(forwarded).isTrue();
        assertThat(breaker.state()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void serverErrorResponsesOpenTheCircuit() {
        run(respondingWith(HttpStatus.INTERNAL_SERVER_ERROR));
        run(respondingWith(HttpStatus.BAD_GATEWAY));

        assertThat(breaker.state()).isEqualTo(CircuitBreaker.State.OPEN);
        assertThat(registry.get("gateway.upstream.failures").counter().count()).isEqualTo(2.0);
    }

    @Test
    void upstreamErrorsOpenTheCircuit() {
        run(exchange -> Mono.error(new IllegalStateException("connection refused")));
        run(exchange -> Mono.error(new IllegalStateException("connection refused")));

        assertThat(breaker.state()).isEqualTo(CircuitBreaker.State.OPEN);
    }

    @Test
    void clientErrorResponsesAreNotFailures() {
        for (int i = 0; i < 4; i++) {
            run(respondingWith(HttpStatus.NOT_FOUND));
        }

        assertThat(breaker.state()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void statusExceptionsBelow500AreNeutral() {
        for (int i = 0; i < 4; i++) {
            run(exchange -> Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST)));
        }

        assertThat(breaker.state()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void anOpenCircuitRejectsWithoutCallingTheUpstream() {
        run(respondingWith(HttpStatus.INTERNAL_SERVER_ERROR));
        run(respondingWith(HttpStatus.INTERNAL_SERVER_ERROR));
        AtomicBoolean forwarded = new AtomicBoolean();

        MockServerWebExchange exchange = run(chainExchange -> {
            forwarded.set(true);
            return Mono.empty();
        });

        assertThat(forwarded).isFalse();
        assertThat(exchange.getResponse().getStatusCode().value()).isEqualTo(503);
        assertThat(exchange.getResponse().getHeaders().getFirst("Retry-After")).isEqualTo("10");
        assertThat(registry.get("gateway.upstream.circuit.rejections").counter().count()).isEqualTo(1.0);
    }
}
