package com.aigateway.gateway.resilience;

import com.aigateway.gateway.metrics.GatewayMetrics;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class UpstreamCircuitBreakerFilter implements GlobalFilter, Ordered {

    private final CircuitBreaker breaker;
    private final GatewayMetrics metrics;

    public UpstreamCircuitBreakerFilter(CircuitBreaker breaker, GatewayMetrics metrics) {
        this.breaker = breaker;
        this.metrics = metrics;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!breaker.tryAcquirePermission()) {
            metrics.circuitRejected();
            return reject(exchange);
        }

        AtomicBoolean finished = new AtomicBoolean();
        return chain.filter(exchange)
                .doOnSuccess(ignored -> {
                    if (finished.compareAndSet(false, true)) {
                        HttpStatusCode status = exchange.getResponse().getStatusCode();
                        if (status != null && status.is5xxServerError()) {
                            metrics.upstreamFailed();
                            breaker.onFailure();
                        } else {
                            breaker.onSuccess();
                        }
                    }
                })
                .doOnError(error -> {
                    if (finished.compareAndSet(false, true)) {
                        if (isUpstreamFailure(error)) {
                            metrics.upstreamFailed();
                            breaker.onFailure();
                        } else {
                            breaker.onCancel();
                        }
                    }
                })
                .doOnCancel(() -> {
                    if (finished.compareAndSet(false, true)) {
                        breaker.onCancel();
                    }
                });
    }

    private static boolean isUpstreamFailure(Throwable error) {
        if (error instanceof ResponseStatusException statusException) {
            return statusException.getStatusCode().is5xxServerError();
        }
        return true;
    }

    private Mono<Void> reject(ServerWebExchange exchange) {
        var response = exchange.getResponse();
        response.setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        long retryAfterSeconds = Math.max(1, (breaker.retryAfter().toMillis() + 999) / 1000);
        response.getHeaders().set(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
        String json = "{\"error\":\"upstream_unavailable\",\"message\":\"The upstream service is temporarily unavailable\"}";
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
    }

    @Override
    public int getOrder() {
        return -80;
    }
}
