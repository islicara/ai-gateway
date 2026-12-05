package com.aigateway.gateway.http;

import org.springframework.web.server.ServerWebExchange;

public final class RequestIds {

    public static final String HEADER = "X-Request-Id";

    private RequestIds() {}

    public static String of(ServerWebExchange exchange) {
        String value = exchange.getRequest().getHeaders().getFirst(HEADER);
        return value == null ? "-" : value;
    }
}
