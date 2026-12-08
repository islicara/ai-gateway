package com.aigateway.gateway.config;

import com.aigateway.gateway.resilience.ResilienceProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.cloud.gateway.support.RouteMetadataUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RouteConfig {

    @Bean
    RouteLocator routes(RouteLocatorBuilder builder, ResilienceProperties resilience,
                        @Value("${gateway.upstream.uri}") String upstreamUri) {
        return builder.routes()
                .route("upstream", r -> r.path("/api/**")
                        .filters(f -> resilience.retries() > 0 ? f.retry(resilience.retries()) : f)
                        .uri(upstreamUri)
                        .metadata(RouteMetadataUtils.CONNECT_TIMEOUT_ATTR, (int) resilience.connectTimeout().toMillis())
                        .metadata(RouteMetadataUtils.RESPONSE_TIMEOUT_ATTR, resilience.responseTimeout().toMillis()))
                .build();
    }
}
