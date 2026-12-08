package com.aigateway.gateway.resilience;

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
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "resilience.retries=0",
        "resilience.window-size=4",
        "resilience.minimum-calls=4",
        "resilience.failure-rate-threshold=0.5",
        "resilience.open-duration=1500ms",
        "resilience.half-open-calls=1"})
@Testcontainers
class CircuitBreakerEndToEndTest {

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

    @Test
    void opensAfterRepeatedFailuresFailsFastAndRecovers() throws Exception {
        String key = GatewayTestSupport.seedKey(redisTemplate);
        upstream.handler((method, call) -> 500);

        for (int i = 0; i < 4; i++) {
            assertThat(GatewayTestSupport.send(port, "GET", "/api/items/" + i, key).statusCode()).isEqualTo(500);
        }
        assertThat(upstream.calls()).isEqualTo(4);

        HttpResponse<String> rejected = GatewayTestSupport.send(port, "GET", "/api/items/5", key);
        assertThat(rejected.statusCode()).isEqualTo(503);
        assertThat(rejected.body()).contains("upstream_unavailable");
        assertThat(rejected.headers().firstValue("Retry-After")).isPresent();
        assertThat(upstream.calls()).isEqualTo(4);

        upstream.handler((method, call) -> 200);
        Thread.sleep(1700);

        assertThat(GatewayTestSupport.send(port, "GET", "/api/items/6", key).statusCode()).isEqualTo(200);
        assertThat(GatewayTestSupport.send(port, "GET", "/api/items/7", key).statusCode()).isEqualTo(200);
        assertThat(upstream.calls()).isEqualTo(6);
    }
}
