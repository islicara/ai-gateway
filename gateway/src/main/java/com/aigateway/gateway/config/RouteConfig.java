package com.aigateway.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RouteConfig {

    @Bean
    RouteLocator routes(RouteLocatorBuilder builder,
                        @Value("${gateway.upstream.uri}") String upstreamUri) {
        return builder.routes()
                .route("upstream", r -> r.path("/api/**").uri(upstreamUri))
                .build();
    }
}
