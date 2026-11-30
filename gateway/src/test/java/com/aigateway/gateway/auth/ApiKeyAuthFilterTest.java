package com.aigateway.gateway.auth;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class ApiKeyAuthFilterTest {

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7").withExposedPorts(6379);

    static HttpServer upstream;
    static final AtomicReference<Map<String, String>> lastUpstreamHeaders = new AtomicReference<>(Map.of());

    @BeforeAll
    static void startUpstream() throws IOException {
        upstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        upstream.createContext("/", exchange -> {
            Map<String, String> headers = new HashMap<>();
            exchange.getRequestHeaders().forEach((name, values) -> headers.put(name.toLowerCase(), values.get(0)));
            lastUpstreamHeaders.set(headers);
            byte[] body = "ok".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        upstream.start();
    }

    @AfterAll
    static void stopUpstream() {
        upstream.stop(0);
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
        registry.add("gateway.upstream.uri", () -> "http://127.0.0.1:" + upstream.getAddress().getPort());
    }

    @Value("${local.server.port}")
    int port;

    @Autowired
    ReactiveStringRedisTemplate redisTemplate;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void missingKeyIsRejected() throws Exception {
        HttpResponse<String> response = get("/api/orders");

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).contains("missing_api_key");
        assertThat(response.headers().firstValue("X-Request-Id")).isPresent();
    }

    @Test
    void unknownKeyIsRejected() throws Exception {
        HttpResponse<String> response = get("/api/orders", "X-API-Key", "gw_not_a_real_key");

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).contains("invalid_api_key");
    }

    @Test
    void validKeyIsForwardedWithTrustedHeaders() throws Exception {
        seedKey("gw_valid_key_1", "client-1", "pro");

        HttpResponse<String> response = get("/api/orders", "X-API-Key", "gw_valid_key_1");

        assertThat(response.statusCode()).isEqualTo(200);
        Map<String, String> seen = lastUpstreamHeaders.get();
        assertThat(seen).containsEntry("x-client-id", "client-1").containsEntry("x-client-plan", "pro");
        assertThat(seen).doesNotContainKey("x-api-key");
    }

    @Test
    void spoofedClientHeadersAreOverwritten() throws Exception {
        seedKey("gw_valid_key_2", "client-2", "free");

        get("/api/orders", "X-API-Key", "gw_valid_key_2",
                "X-Client-Id", "attacker", "X-Client-Plan", "enterprise");

        Map<String, String> seen = lastUpstreamHeaders.get();
        assertThat(seen).containsEntry("x-client-id", "client-2").containsEntry("x-client-plan", "free");
    }

    @Test
    void revokedKeyStopsWorkingImmediately() throws Exception {
        String redisKey = seedKey("gw_valid_key_3", "client-3", "pro");
        assertThat(get("/api/orders", "X-API-Key", "gw_valid_key_3").statusCode()).isEqualTo(200);

        redisTemplate.delete(redisKey).block();

        assertThat(get("/api/orders", "X-API-Key", "gw_valid_key_3").statusCode()).isEqualTo(401);
    }

    private String seedKey(String rawKey, String clientId, String plan) {
        String redisKey = "gw:key:" + ApiKeyHasher.sha256Hex(rawKey);
        redisTemplate.opsForHash().putAll(redisKey,
                Map.of("clientId", clientId, "plan", plan, "rpm", "600", "burst", "200")).block();
        return redisKey;
    }

    private HttpResponse<String> get(String path, String... headers) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET();
        if (headers.length > 0) {
            builder.headers(headers);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
