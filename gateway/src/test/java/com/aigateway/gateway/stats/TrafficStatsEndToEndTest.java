package com.aigateway.gateway.stats;

import com.aigateway.gateway.auth.ApiKeyHasher;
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

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class TrafficStatsEndToEndTest {

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7").withExposedPorts(6379);

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
        registry.add("gateway.upstream.uri", () -> "http://127.0.0.1:1");
    }

    @Value("${local.server.port}")
    int port;

    @Autowired
    ReactiveStringRedisTemplate redisTemplate;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void recordsRequestsUpstreamErrorsRateLimitedCallsAndPaths() throws Exception {
        String clientId = "client-" + UUID.randomUUID();
        String apiKey = seedClient(clientId, 6, 2);

        for (int i = 0; i < 4; i++) {
            get("/api/orders/" + i, apiKey);
        }

        Map<String, Long> totals = awaitRequests(clientId, 4);
        assertThat(totals)
                .containsEntry("req", 4L)
                .containsEntry("limited", 2L)
                .containsEntry("err5xx", 2L);
        assertThat(StatsTestSupport.distinctPaths(redisTemplate, clientId)).isEqualTo(4);
    }

    private Map<String, Long> awaitRequests(String clientId, long expected) throws InterruptedException {
        Map<String, Long> totals = StatsTestSupport.totals(redisTemplate, clientId);
        for (int i = 0; i < 50 && totals.getOrDefault("req", 0L) < expected; i++) {
            Thread.sleep(100);
            totals = StatsTestSupport.totals(redisTemplate, clientId);
        }
        return totals;
    }

    private String seedClient(String clientId, int rpm, int burst) {
        String apiKey = "gw_test_" + UUID.randomUUID();
        redisTemplate.opsForHash().putAll("gw:key:" + ApiKeyHasher.sha256Hex(apiKey),
                Map.of("clientId", clientId, "plan", "free",
                        "rpm", String.valueOf(rpm), "burst", String.valueOf(burst))).block();
        return apiKey;
    }

    private HttpResponse<String> get(String path, String apiKey) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("X-API-Key", apiKey)
                .GET()
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
