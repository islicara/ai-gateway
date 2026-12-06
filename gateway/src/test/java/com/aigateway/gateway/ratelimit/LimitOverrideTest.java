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

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers
class LimitOverrideTest {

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
    void appliesTheOverrideFromTheLimitKey() {
        String client = newClient();
        setOverride(client, "6", "2");

        ClientRateLimiter.Decision first = limiter.tryAcquire(client, 600, 200).block();

        assertThat(first.limit()).isEqualTo(6);
        assertThat(first.allowed()).isTrue();
        assertThat(limiter.tryAcquire(client, 600, 200).block().allowed()).isTrue();
        assertThat(limiter.tryAcquire(client, 600, 200).block().allowed()).isFalse();
    }

    @Test
    void usesThePlanLimitWhenThereIsNoOverride() {
        ClientRateLimiter.Decision decision = limiter.tryAcquire(newClient(), 600, 200).block();

        assertThat(decision.limit()).isEqualTo(600);
        assertThat(decision.remaining()).isEqualTo(199);
    }

    @Test
    void aTighterOverrideTakesEffectOnAnExistingBucketImmediately() {
        String client = newClient();
        assertThat(limiter.tryAcquire(client, 600, 5).block().remaining()).isEqualTo(4);

        setOverride(client, "60", "1");

        ClientRateLimiter.Decision allowed = limiter.tryAcquire(client, 600, 5).block();
        assertThat(allowed.allowed()).isTrue();
        assertThat(allowed.remaining()).isEqualTo(0);
        assertThat(allowed.limit()).isEqualTo(60);
        assertThat(limiter.tryAcquire(client, 600, 5).block().allowed()).isFalse();
    }

    @Test
    void invalidOverridesAreIgnored() {
        String zero = newClient();
        setOverride(zero, "0", "-1");
        String text = newClient();
        setOverride(text, "abc", "xyz");

        assertThat(limiter.tryAcquire(zero, 600, 200).block().limit()).isEqualTo(600);
        assertThat(limiter.tryAcquire(text, 600, 200).block().limit()).isEqualTo(600);
    }

    @Test
    void removingTheOverrideRestoresThePlanLimit() {
        String client = newClient();
        setOverride(client, "6", "2");
        assertThat(limiter.tryAcquire(client, 600, 200).block().limit()).isEqualTo(6);

        redisTemplate.delete("gw:limit:" + client).block();

        assertThat(limiter.tryAcquire(client, 600, 200).block().limit()).isEqualTo(600);
    }

    @Test
    void anOverrideCanNeverRaiseThePlanLimit() {
        String client = newClient();
        setOverride(client, "5000", "5000");

        ClientRateLimiter.Decision decision = limiter.tryAcquire(client, 600, 200).block();

        assertThat(decision.limit()).isEqualTo(600);
        assertThat(decision.remaining()).isEqualTo(199);
    }

    private void setOverride(String client, String rpm, String burst) {
        redisTemplate.opsForHash().putAll("gw:limit:" + client, Map.of("rpm", rpm, "burst", burst)).block();
    }

    private static String newClient() {
        return "client-" + UUID.randomUUID();
    }
}
