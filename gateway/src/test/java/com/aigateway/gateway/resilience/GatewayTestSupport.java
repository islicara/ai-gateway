package com.aigateway.gateway.resilience;

import com.aigateway.gateway.auth.ApiKeyHasher;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;

final class GatewayTestSupport {

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private GatewayTestSupport() {}

    static String seedKey(ReactiveStringRedisTemplate redis) {
        return seedKey(redis, 6000, 1000);
    }

    static String seedKey(ReactiveStringRedisTemplate redis, int rpm, int burst) {
        String apiKey = "gw_resilience_" + UUID.randomUUID();
        redis.opsForHash().putAll("gw:key:" + ApiKeyHasher.sha256Hex(apiKey),
                Map.of("clientId", "client-" + UUID.randomUUID(), "plan", "pro",
                        "rpm", String.valueOf(rpm), "burst", String.valueOf(burst))).block();
        return apiKey;
    }

    static HttpResponse<String> send(int port, String method, String path, String apiKey) throws Exception {
        HttpRequest.BodyPublisher body = method.equals("POST")
                ? HttpRequest.BodyPublishers.ofString("{}")
                : HttpRequest.BodyPublishers.noBody();
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("X-API-Key", apiKey)
                .method(method, body)
                .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
