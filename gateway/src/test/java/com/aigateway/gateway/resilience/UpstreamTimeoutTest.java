package com.aigateway.gateway.resilience;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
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
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "resilience.response-timeout=400ms",
        "resilience.retries=0",
        "resilience.window-size=1000",
        "resilience.minimum-calls=1000"})
@Testcontainers
class UpstreamTimeoutTest {

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7").withExposedPorts(6379);

    static FakeUpstream upstream;

    @BeforeAll
    static void startUpstream() throws IOException {
        upstream = new FakeUpstream();
    }

    @AfterAll
    static void stopUpstream() {
        upstream.stop();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
        registry.add("gateway.upstream.uri", () -> "http://127.0.0.1:" + upstream.port());
    }

    @Value("${local.server.port}")
    int port;

    @Autowired
    ReactiveStringRedisTemplate redisTemplate;

    @BeforeEach
    void reset() {
        upstream.reset();
    }

    @Test
    void aSlowUpstreamIsCutOffWithAGatewayTimeout() throws Exception {
        String key = GatewayTestSupport.seedKey(redisTemplate);
        upstream.handler((method, call) -> {
            Thread.sleep(3000);
            return 200;
        });

        long start = System.nanoTime();
        HttpResponse<String> response = GatewayTestSupport.send(port, "GET", "/api/items/1", key);
        long elapsedMillis = (System.nanoTime() - start) / 1_000_000;

        assertThat(response.statusCode()).isEqualTo(504);
        assertThat(elapsedMillis).isLessThan(2000);
    }

    @Test
    void aFastUpstreamIsUnaffected() throws Exception {
        String key = GatewayTestSupport.seedKey(redisTemplate);

        HttpResponse<String> response = GatewayTestSupport.send(port, "GET", "/api/items/1", key);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(upstream.calls()).isEqualTo(1);
    }
}
