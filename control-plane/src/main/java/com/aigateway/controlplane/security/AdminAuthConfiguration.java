package com.aigateway.controlplane.security;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AdminAuthProperties.class)
public class AdminAuthConfiguration {

    @Bean
    AdminAuthFilter adminAuthFilter(AdminAuthProperties properties) {
        return new AdminAuthFilter(properties);
    }
}
