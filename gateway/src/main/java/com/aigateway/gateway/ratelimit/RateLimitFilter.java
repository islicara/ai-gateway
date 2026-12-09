package com.aigateway.gateway.ratelimit;

import com.aigateway.gateway.auth.ClientIdentity;
import com.aigateway.gateway.http.RequestIds;
import com.aigateway.gateway.metrics.GatewayMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

@Component
public class RateLimitFilter implements GlobalFilter, Ordered {

    public static final String LIMIT_HEADER = "X-RateLimit-Limit";
    public static final String REMAINING_HEADER = "X-RateLimit-Remaining";

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);
    private static final Duration LIMITER_TIMEOUT = Duration.ofMillis(500);

    private final GatewayMetrics metrics;
    private final ClientRateLimiter limiter;

    public RateLimitFilter(GatewayMetrics metrics, ClientRateLimiter limiter) {
        this.metrics = metrics;
        this.limiter = limiter;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ClientIdentity identity = exchange.getAttribute(ClientIdentity.ATTRIBUTE);
        if (identity == null) {
            return chain.filter(exchange);
        }

        return limiter.tryAcquire(identity.clientId(), identity.rpm(), identity.burst())
                .timeout(LIMITER_TIMEOUT)
                .onErrorResume(ex -> {
                    log.warn("rate limiter unavailable, admitting request request_id={} client={} cause={}",
                            RequestIds.of(exchange), identity.clientId(), ex.toString());
                    return Mono.just(ClientRateLimiter.Decision.failOpen());
                })
                .flatMap(decision -> apply(exchange, chain, identity, decision));
    }

    private Mono<Void> apply(ServerWebExchange exchange, GatewayFilterChain chain,
                             ClientIdentity identity, ClientRateLimiter.Decision decision) {
        metrics.rateLimitDecision(identity.plan(), outcome(decision));

        HttpHeaders headers = exchange.getResponse().getHeaders();
        if (!decision.degraded()) {
            headers.set(LIMIT_HEADER, String.valueOf(decision.limit() > 0 ? decision.limit() : identity.rpm()));
            headers.set(REMAINING_HEADER, String.valueOf(decision.remaining()));
        }
        if (decision.allowed()) {
            return chain.filter(exchange);
        }
        long retryAfterSeconds = Math.max(1, (decision.retryAfterMillis() + 999) / 1000);
        headers.set(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
        return reject(exchange);
    }

    private static String outcome(ClientRateLimiter.Decision decision) {
        if (decision.degraded()) {
            if (decision.limit() < 0) {
                return "fail_open";
            }
            return decision.allowed() ? "fallback_allowed" : "fallback_rejected";
        }
        return decision.allowed() ? "allowed" : "rejected";
    }

    private Mono<Void> reject(ServerWebExchange exchange) {
        var response = exchange.getResponse();
        response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String json = "{\"error\":\"rate_limited\",\"message\":\"Too many requests\"}";
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
    }

    @Override
    public int getOrder() {
        return -90;
    }
}
