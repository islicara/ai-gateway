package com.aigateway.gateway.security;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
@EnableConfigurationProperties(GatewaySecurityProperties.class)
public class SecurityConfiguration {

    @Bean
    ClientAddressResolver clientAddressResolver(GatewaySecurityProperties properties) {
        return new ClientAddressResolver(properties.trustedProxies());
    }

    @Bean
    FailedAuthTracker failedAuthTracker(GatewaySecurityProperties properties) {
        return new FailedAuthTracker(properties.failureLimit(), properties.failureWindow(),
                properties.lockDuration(), properties.maxTrackedAddresses(), Clock.systemUTC());
    }
}
