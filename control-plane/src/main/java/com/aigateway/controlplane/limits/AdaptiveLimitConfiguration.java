package com.aigateway.controlplane.limits;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@EnableConfigurationProperties(AdaptiveLimitProperties.class)
public class AdaptiveLimitConfiguration {

    @Bean
    LimitPolicy limitPolicy(AdaptiveLimitProperties properties) {
        return new LimitPolicy(properties);
    }
}
