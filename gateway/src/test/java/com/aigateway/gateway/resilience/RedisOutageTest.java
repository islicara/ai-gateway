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
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.IOException;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "resilience.retries=0",
        "resilience.window-size=1000",
        "resilience.minimum-calls=1000",
        "resilience.redis.limiter-timeout=150ms",
        "resilience.redis.lookup-timeout=300ms",
        "resilience.redis.stats-timeout=300ms",
        "resilience.redis.window-size=4",
        "resilience.redis.minimum-calls=2",
        "resilience.redis.open-duration=2s",
        "resilience.redis.half-open-calls=1"})
@Testcontainers
class RedisOutageTest {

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

    private HttpResponse<String> send(String apiKey) throws Exception {
        return GatewayTestSupport.send(port, "GET", "/api/items/1", apiKey);
    }

    private static void pauseRedis() {
        DockerClientFactory.instance().client().pauseContainerCmd(redis.getContainerId()).exec();
    }

    private static void unpauseRedis() {
        DockerClientFactory.instance().client().unpauseContainerCmd(redis.getContainerId()).exec();
    }

    @Test
    void cachedClientsKeepWorkingWithLocalLimitsWhileRedisIsDownAndRecoverAfterwards() throws Exception {
        String cachedKey = GatewayTestSupport.seedKey(redisTemplate, 6, 3);
        HttpResponse<String> warm = send(cachedKey);
        assertThat(warm.statusCode()).isEqualTo(200);
        assertThat(warm.headers().firstValue("X-RateLimit-Limit")).hasValue("6");

        pauseRedis();
        try {
            HttpResponse<String> first = send(cachedKey);
            assertThat(first.statusCode()).isEqualTo(200);
            assertThat(first.headers().firstValue("X-RateLimit-Limit")).isEmpty();

            long start = System.nanoTime();
            assertThat(send(cachedKey).statusCode()).isEqualTo(200);
            assertThat(send(cachedKey).statusCode()).isEqualTo(200);
            HttpResponse<String> limited = send(cachedKey);
            long elapsedMillis = (System.nanoTime() - start) / 1_000_000;

            assertThat(limited.statusCode()).isEqualTo(429);
            assertThat(limited.headers().firstValue("Retry-After")).isPresent();
            assertThat(elapsedMillis).isLessThan(2000);

            HttpResponse<String> unknown = send("gw_never_issued");
            assertThat(unknown.statusCode()).isEqualTo(503);
            assertThat(unknown.body()).contains("auth_unavailable");
        } finally {
            unpauseRedis();
        }

        Thread.sleep(2300);
        String freshKey = GatewayTestSupport.seedKey(redisTemplate, 6, 3);

        HttpResponse<String> recovered = send(freshKey);

        assertThat(recovered.statusCode()).isEqualTo(200);
        assertThat(recovered.headers().firstValue("X-RateLimit-Limit")).hasValue("6");
    }
}
