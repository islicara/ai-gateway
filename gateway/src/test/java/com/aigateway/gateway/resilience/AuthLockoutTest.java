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
        "resilience.window-size=1000",
        "resilience.minimum-calls=1000",
        "gateway.security.failure-limit=3",
        "gateway.security.failure-window=1m",
        "gateway.security.lock-duration=2s"})
@Testcontainers
class AuthLockoutTest {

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

    @Test
    void repeatedFailuresLockOutInvalidKeysWithoutAffectingValidOnes() throws Exception {
        String validKey = GatewayTestSupport.seedKey(redisTemplate);

        assertThat(send("gw_bad_1").statusCode()).isEqualTo(401);
        assertThat(send("gw_bad_2").statusCode()).isEqualTo(401);

        HttpResponse<String> locked = send("gw_bad_3");
        assertThat(locked.statusCode()).isEqualTo(429);
        assertThat(locked.body()).contains("too_many_failed_attempts");
        assertThat(locked.headers().firstValue("Retry-After")).isPresent();
        assertThat(send("gw_bad_4").statusCode()).isEqualTo(429);

        assertThat(send(validKey).statusCode()).isEqualTo(200);

        Thread.sleep(2300);
        assertThat(send("gw_bad_5").statusCode()).isEqualTo(401);
    }
}
