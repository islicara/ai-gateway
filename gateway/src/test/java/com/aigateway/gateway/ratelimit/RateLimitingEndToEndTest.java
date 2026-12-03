package com.aigateway.gateway.ratelimit;

import com.aigateway.gateway.auth.ApiKeyHasher;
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
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class RateLimitingEndToEndTest {

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7").withExposedPorts(6379);

    static HttpServer upstream;

    @BeforeAll
    static void startUpstream() throws IOException {
        upstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        upstream.createContext("/", exchange -> {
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
    void rejectsRequestsBeyondBurstWithRetryAfter() throws Exception {
        String apiKey = seedClient(6, 3);

        HttpResponse<String> first = get(apiKey);
        assertThat(first.statusCode()).isEqualTo(200);
        assertThat(first.headers().firstValue("X-RateLimit-Limit")).hasValue("6");
        assertThat(first.headers().firstValue("X-RateLimit-Remaining")).hasValue("2");

        assertThat(get(apiKey).statusCode()).isEqualTo(200);
        assertThat(get(apiKey).statusCode()).isEqualTo(200);

        HttpResponse<String> limited = get(apiKey);
        assertThat(limited.statusCode()).isEqualTo(429);
        assertThat(limited.body()).contains("rate_limited");
        assertThat(limited.headers().firstValue("Retry-After")).isPresent();
        assertThat(limited.headers().firstValue("X-RateLimit-Remaining")).hasValue("0");
    }

    @Test
    void limitsAreIndependentPerClient() throws Exception {
        String busyKey = seedClient(6, 1);
        String quietKey = seedClient(6, 1);

        assertThat(get(busyKey).statusCode()).isEqualTo(200);
        assertThat(get(busyKey).statusCode()).isEqualTo(429);
        assertThat(get(quietKey).statusCode()).isEqualTo(200);
    }

    private String seedClient(int rpm, int burst) {
        String apiKey = "gw_test_" + UUID.randomUUID();
        String clientId = "client-" + UUID.randomUUID();
        redisTemplate.opsForHash().putAll("gw:key:" + ApiKeyHasher.sha256Hex(apiKey),
                Map.of("clientId", clientId, "plan", "free",
                        "rpm", String.valueOf(rpm), "burst", String.valueOf(burst))).block();
        return apiKey;
    }

    private HttpResponse<String> get(String apiKey) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/orders"))
                .header("X-API-Key", apiKey)
                .GET()
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
