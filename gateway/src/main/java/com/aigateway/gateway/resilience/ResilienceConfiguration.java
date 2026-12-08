package com.aigateway.gateway.resilience;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
@EnableConfigurationProperties(ResilienceProperties.class)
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
}
