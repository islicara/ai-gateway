package com.aigateway.gateway.filter;

import com.aigateway.gateway.auth.ClientIdentity;
import com.aigateway.gateway.http.RequestIds;
import com.aigateway.gateway.metrics.GatewayMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Component
public class RequestLoggingFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);

    private final GatewayMetrics metrics;

    public RequestLoggingFilter(GatewayMetrics metrics) {
        this.metrics = metrics;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        long start = System.nanoTime();

        String incoming = exchange.getRequest().getHeaders().getFirst(RequestIds.HEADER);
        String requestId = (incoming != null && incoming.matches("[A-Za-z0-9-]{8,64}"))
                ? incoming : UUID.randomUUID().toString();

        var request = exchange.getRequest().mutate().header(RequestIds.HEADER, requestId).build();
        ServerWebExchange mutated = exchange.mutate().request(request).build();
        mutated.getResponse().getHeaders().set(RequestIds.HEADER, requestId);

        String method = request.getMethod().name();
        String path = request.getURI().getRawPath();

        return chain.filter(mutated).doFinally(signal -> {
            ClientIdentity client = mutated.getAttribute(ClientIdentity.ATTRIBUTE);
            HttpStatusCode statusCode = mutated.getResponse().getStatusCode();
            int status = statusCode == null ? 0 : statusCode.value();
            long durationNanos = System.nanoTime() - start;
            long durationMillis = durationNanos / 1_000_000;
            String clientId = client == null ? "-" : client.clientId();

            metrics.requestCompleted(client == null ? GatewayMetrics.NO_PLAN : client.plan(), status, durationNanos);

            log.atInfo()
                    .addKeyValue("request_id", requestId)
                    .addKeyValue("method", method)
                    .addKeyValue("path", path)
                    .addKeyValue("status", status)
                    .addKeyValue("client_id", clientId)
                    .addKeyValue("duration_ms", durationMillis)
                    .log("request completed request_id={} method={} path={} status={} client={} duration_ms={}",
                            requestId, method, path, status, clientId, durationMillis);
        });
    }

    @Override
    public int getOrder() {
        return -200;
    }
}
