package com.aigateway.gateway.ratelimit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers
class RedisTokenBucketLimiterTest {

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7").withExposedPorts(6379);

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    }

    @Autowired
    ClientRateLimiter limiter;

    @Autowired
    ReactiveStringRedisTemplate redisTemplate;

    @Test
    void allowsBurstThenRejects() {
        String client = newClient();

        for (int i = 0; i < 3; i++) {
            assertThat(limiter.tryAcquire(client, 6, 3).block().allowed()).isTrue();
        }

        ClientRateLimiter.Decision denied = limiter.tryAcquire(client, 6, 3).block();
        assertThat(denied.allowed()).isFalse();
        assertThat(denied.retryAfterMillis()).isBetween(9_000L, 10_000L);
    }

    @Test
    void reportsRemainingTokens() {
        String client = newClient();

        assertThat(limiter.tryAcquire(client, 6, 3).block().remaining()).isEqualTo(2);
        assertThat(limiter.tryAcquire(client, 6, 3).block().remaining()).isEqualTo(1);
        assertThat(limiter.tryAcquire(client, 6, 3).block().remaining()).isEqualTo(0);
    }

    @Test
    void refillsOverTime() throws InterruptedException {
        String client = newClient();

        assertThat(limiter.tryAcquire(client, 600, 1).block().allowed()).isTrue();
        assertThat(limiter.tryAcquire(client, 600, 1).block().allowed()).isFalse();

        Thread.sleep(250);

        assertThat(limiter.tryAcquire(client, 600, 1).block().allowed()).isTrue();
    }

    @Test
    void clientsDoNotShareBuckets() {
        String first = newClient();
        String second = newClient();

        assertThat(limiter.tryAcquire(first, 6, 1).block().allowed()).isTrue();
        assertThat(limiter.tryAcquire(first, 6, 1).block().allowed()).isFalse();
        assertThat(limiter.tryAcquire(second, 6, 1).block().allowed()).isTrue();
    }

    @Test
    void bucketKeysExpire() {
        String client = newClient();

        limiter.tryAcquire(client, 6, 3).block();

        Duration ttl = redisTemplate.getExpire("gw:bucket:" + client).block();
        assertThat(ttl).isPositive();
    }

    private static String newClient() {
        return "client-" + UUID.randomUUID();
    }
}
