package com.aigateway.gateway.stats;

import com.aigateway.gateway.auth.ClientIdentity;
import com.aigateway.gateway.metrics.GatewayMetrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TrafficStatsFilterTest {

    private record Call(String clientId, String path, int status) {}

    private static final ClientIdentity IDENTITY = new ClientIdentity("client-1", "free", 60, 10);

    @Test
    void recordsAuthenticatedRequestWithFinalStatus() {
        List<Call> calls = new ArrayList<>();
        TrafficStatsFilter filter = new TrafficStatsFilter(new GatewayMetrics(new SimpleMeterRegistry()), (clientId, path, status, latency) -> {
            calls.add(new Call(clientId, path, status));
            return Mono.empty();
        });
        MockServerWebExchange exchange = exchange("/api/orders/42?expand=true", true);

        filter.filter(exchange, ex -> {
            ex.getResponse().setStatusCode(HttpStatus.CREATED);
            return Mono.empty();
        }).block();

        assertThat(calls).containsExactly(new Call("client-1", "/api/orders/42", 201));
    }

    @Test
    void skipsRequestsWithoutIdentity() {
        List<Call> calls = new ArrayList<>();
        TrafficStatsFilter filter = new TrafficStatsFilter(new GatewayMetrics(new SimpleMeterRegistry()), (clientId, path, status, latency) -> {
            calls.add(new Call(clientId, path, status));
            return Mono.empty();
        });
        MockServerWebExchange exchange = exchange("/api/orders", false);

        filter.filter(exchange, ex -> Mono.empty()).block();

        assertThat(calls).isEmpty();
    }

    @Test
    void recorderFailureDoesNotAffectResponse() {
        TrafficStatsFilter filter = new TrafficStatsFilter(new GatewayMetrics(new SimpleMeterRegistry()), (clientId, path, status, latency) ->
                Mono.error(new IllegalStateException("redis down")));
        MockServerWebExchange exchange = exchange("/api/orders", true);

        filter.filter(exchange, ex -> {
            ex.getResponse().setStatusCode(HttpStatus.OK);
            return Mono.empty();
        }).block();

        assertThat(exchange.getResponse().getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void truncatesVeryLongPaths() {
        List<Call> calls = new ArrayList<>();
        TrafficStatsFilter filter = new TrafficStatsFilter(new GatewayMetrics(new SimpleMeterRegistry()), (clientId, path, status, latency) -> {
            calls.add(new Call(clientId, path, status));
            return Mono.empty();
        });
        MockServerWebExchange exchange = exchange("/api/" + "a".repeat(500), true);

        filter.filter(exchange, ex -> Mono.empty()).block();

        assertThat(calls).hasSize(1);
        assertThat(calls.get(0).path()).hasSize(256);
    }

    private static MockServerWebExchange exchange(String uri, boolean authenticated) {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get(uri).build());
        if (authenticated) {
            exchange.getAttributes().put(ClientIdentity.ATTRIBUTE, IDENTITY);
        }
        return exchange;
    }
}
