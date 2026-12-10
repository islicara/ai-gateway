package com.aigateway.gateway.auth;

import com.aigateway.gateway.http.RequestIds;
import com.aigateway.gateway.metrics.GatewayMetrics;
import com.aigateway.gateway.resilience.LogThrottle;
import com.aigateway.gateway.resilience.RedisGuard;
import com.aigateway.gateway.resilience.RedisResilienceProperties;
import com.aigateway.gateway.resilience.RedisUnavailableException;
import com.aigateway.gateway.security.ClientAddressResolver;
import com.aigateway.gateway.security.FailedAuthTracker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Optional;

@Component
public class ApiKeyAuthFilter implements GlobalFilter, Ordered {

    public static final String API_KEY_HEADER = "X-API-Key";
    public static final String CLIENT_ID_HEADER = "X-Client-Id";
    public static final String CLIENT_PLAN_HEADER = "X-Client-Plan";

    private static final Logger log = LoggerFactory.getLogger(ApiKeyAuthFilter.class);
    private static final String KEY_PREFIX = "gw:key:";

    private final GatewayMetrics metrics;
    private final ReactiveStringRedisTemplate redis;
    private final RedisGuard guard;
    private final StaleKeyCache cache;
    private final RedisResilienceProperties properties;
    private final ClientAddressResolver addressResolver;
    private final FailedAuthTracker failedAuthTracker;
    private final LogThrottle throttle = new LogThrottle(10_000, Clock.systemUTC());

    public ApiKeyAuthFilter(GatewayMetrics metrics, ReactiveStringRedisTemplate redis, RedisGuard guard,
                            StaleKeyCache cache, RedisResilienceProperties properties,
                            ClientAddressResolver addressResolver, FailedAuthTracker failedAuthTracker) {
        this.metrics = metrics;
        this.redis = redis;
        this.guard = guard;
        this.cache = cache;
        this.properties = properties;
        this.addressResolver = addressResolver;
        this.failedAuthTracker = failedAuthTracker;
    }

    private record Lookup(ClientIdentity identity, boolean unavailable) {}

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String apiKey = exchange.getRequest().getHeaders().getFirst(API_KEY_HEADER);
        if (apiKey == null || apiKey.isBlank()) {
            return unauthorized(exchange, "missing_api_key", "Send your API key in the X-API-Key header");
        }

        String keyHash = ApiKeyHasher.sha256Hex(apiKey.trim());

        Mono<Lookup> verified = guard.protect(
                        redis.opsForHash().entries(KEY_PREFIX + keyHash)
                                .collectMap(e -> String.valueOf(e.getKey()), e -> String.valueOf(e.getValue())),
                        properties.lookupTimeout())
                .map(entry -> entry.isEmpty()
                        ? new Lookup(null, false)
                        : new Lookup(ClientIdentity.fromRedis(entry), false))
                .doOnNext(lookup -> remember(keyHash, lookup));

        return verified
                .onErrorResume(error -> fromCache(exchange, keyHash, error))
                .flatMap(lookup -> {
                    if (lookup.unavailable()) {
                        return reject(exchange, HttpStatus.SERVICE_UNAVAILABLE, "auth_unavailable",
                                "Authentication is temporarily unavailable");
                    }
                    if (lookup.identity() == null) {
                        return unauthorized(exchange, "invalid_api_key", "The API key is not valid");
                    }
                    return chain.filter(authenticated(exchange, lookup.identity()));
                });
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange, String code, String message) {
        String address = addressResolver.resolve(exchange);
        FailedAuthTracker.Outcome outcome = failedAuthTracker.recordFailure(address);
        if (outcome.newlyLocked()) {
            log.warn("address locked out after repeated failed authentication address={} request_id={}",
                    address, RequestIds.of(exchange));
        }
        if (outcome.locked()) {
            long retryAfterSeconds = Math.max(1, (outcome.retryAfter().toMillis() + 999) / 1000);
            exchange.getResponse().getHeaders().set(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
            return reject(exchange, HttpStatus.TOO_MANY_REQUESTS, "too_many_failed_attempts",
                    "Too many failed authentication attempts");
        }
        return reject(exchange, HttpStatus.UNAUTHORIZED, code, message);
    }

    private void remember(String keyHash, Lookup lookup) {
        if (lookup.identity() != null) {
            cache.put(keyHash, lookup.identity());
        } else {
            cache.invalidate(keyHash);
        }
    }

    private Mono<Lookup> fromCache(ServerWebExchange exchange, String keyHash, Throwable error) {
        if (!(error instanceof RedisUnavailableException) && throttle.tryAcquire()) {
            log.warn("api key lookup failed, using the cache when possible request_id={} cause={}",
                    RequestIds.of(exchange), error.toString());
        }
        Optional<ClientIdentity> cached = cache.get(keyHash);
        if (cached.isPresent()) {
            metrics.redisFallback("auth_cache");
            return Mono.just(new Lookup(cached.get(), false));
        }
        return Mono.just(new Lookup(null, true));
    }

    private ServerWebExchange authenticated(ServerWebExchange exchange, ClientIdentity identity) {
        var request = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove(API_KEY_HEADER);
                    headers.remove(CLIENT_ID_HEADER);
                    headers.remove(CLIENT_PLAN_HEADER);
                    headers.set(CLIENT_ID_HEADER, identity.clientId());
                    headers.set(CLIENT_PLAN_HEADER, identity.plan());
                })
                .build();
        ServerWebExchange mutated = exchange.mutate().request(request).build();
        mutated.getAttributes().put(ClientIdentity.ATTRIBUTE, identity);
        return mutated;
    }

    private Mono<Void> reject(ServerWebExchange exchange, HttpStatus status, String code, String message) {
        metrics.authRejected(code);
        var response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        if (status == HttpStatus.UNAUTHORIZED) {
            response.getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, "ApiKey realm=\"gateway\"");
        }
        String json = "{\"error\":\"" + code + "\",\"message\":\"" + message + "\"}";
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
    }

    @Override
    public int getOrder() {
        return -100;
    }
}
