package com.aigateway.gateway.filter;

import com.aigateway.gateway.auth.ClientIdentity;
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

    public static final String REQUEST_ID_HEADER = "X-Request-Id";

    private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        long start = System.nanoTime();

        String incoming = exchange.getRequest().getHeaders().getFirst(REQUEST_ID_HEADER);
        String requestId = (incoming != null && incoming.matches("[A-Za-z0-9-]{8,64}"))
                ? incoming : UUID.randomUUID().toString();

        var request = exchange.getRequest().mutate().header(REQUEST_ID_HEADER, requestId).build();
        ServerWebExchange mutated = exchange.mutate().request(request).build();
        mutated.getResponse().getHeaders().set(REQUEST_ID_HEADER, requestId);

        String method = request.getMethod().name();
        String path = request.getURI().getRawPath(); // raw (still encoded) so it cannot inject log lines

        return chain.filter(mutated).doFinally(signal -> {
            ClientIdentity client = mutated.getAttribute(ClientIdentity.ATTRIBUTE);
            HttpStatusCode status = mutated.getResponse().getStatusCode();
            long ms = (System.nanoTime() - start) / 1_000_000;
            log.info("request_id={} method={} path={} status={} client={} duration_ms={}",
                    requestId, method, path,
                    status == null ? 0 : status.value(),
                    client == null ? "-" : client.clientId(),
                    ms);
        });
    }

    @Override
    public int getOrder() {
        return -200; // outermost: wraps authentication
    }
}
