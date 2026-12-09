package com.aigateway.gateway.resilience;

import com.aigateway.gateway.auth.StaleKeyCache;
import com.aigateway.gateway.metrics.GatewayMetrics;
import com.aigateway.gateway.ratelimit.ClientRateLimiter;
import com.aigateway.gateway.ratelimit.FallbackRateLimiter;
import com.aigateway.gateway.ratelimit.LocalRateLimiter;
import com.aigateway.gateway.ratelimit.RedisTokenBucketLimiter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.time.Clock;

@Configuration
@EnableConfigurationProperties({ResilienceProperties.class, RedisResilienceProperties.class})
public class ResilienceConfiguration {

    @Bean
    CircuitBreaker upstreamCircuitBreaker(ResilienceProperties properties, MeterRegistry registry) {
        CircuitBreaker breaker = new CircuitBreaker(
                properties.windowSize(),
                properties.minimumCalls(),
                properties.failureRateThreshold(),
                properties.openDuration(),
                properties.halfOpenCalls(),
                Clock.systemUTC());
        Gauge.builder("gateway.upstream.circuit.state", breaker, b -> b.state().code()).register(registry);
        return breaker;
    }

    @Bean
    RedisGuard redisGuard(RedisResilienceProperties properties, MeterRegistry registry) {
        CircuitBreaker breaker = new CircuitBreaker(
                properties.windowSize(),
                properties.minimumCalls(),
                properties.failureRateThreshold(),
                properties.openDuration(),
                properties.halfOpenCalls(),
                Clock.systemUTC());
        Gauge.builder("gateway.redis.circuit.state", breaker, b -> b.state().code()).register(registry);
        return new RedisGuard(breaker);
    }

    @Bean
    StaleKeyCache staleKeyCache(RedisResilienceProperties properties) {
        return new StaleKeyCache(properties.keyCacheMaxSize(), properties.keyCacheStaleTtl(), Clock.systemUTC());
    }

    @Bean
    LocalRateLimiter localRateLimiter(RedisResilienceProperties properties) {
        return new LocalRateLimiter(properties.localLimiterMaxClients(), Clock.systemUTC());
    }

    @Bean
    @Primary
    ClientRateLimiter fallbackRateLimiter(RedisTokenBucketLimiter redisLimiter, LocalRateLimiter local,
                                          RedisGuard guard, RedisResilienceProperties properties,
                                          GatewayMetrics metrics) {
        return new FallbackRateLimiter(redisLimiter, local, guard, properties.limiterTimeout(), metrics);
    }
}
