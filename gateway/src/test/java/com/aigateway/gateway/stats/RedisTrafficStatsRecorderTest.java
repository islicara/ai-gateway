package com.aigateway.gateway.stats;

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
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers
class RedisTrafficStatsRecorderTest {

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7").withExposedPorts(6379);

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    }

    @Autowired
    TrafficStatsRecorder recorder;

    @Autowired
    ReactiveStringRedisTemplate redisTemplate;

    @Test
    void countsRequestsByStatusClass() {
        String client = newClient();

        recorder.record(client, "/api/a", 200, 10).block();
        recorder.record(client, "/api/a", 404, 20).block();
        recorder.record(client, "/api/b", 500, 30).block();
        recorder.record(client, "/api/c", 429, 0).block();

        Map<String, Long> totals = StatsTestSupport.totals(redisTemplate, client);
        assertThat(totals)
                .containsEntry("req", 4L)
                .containsEntry("err4xx", 1L)
                .containsEntry("err5xx", 1L)
                .containsEntry("limited", 1L)
                .containsEntry("latency_ms", 60L);
    }

    @Test
    void countsDistinctPaths() {
        String client = newClient();

        recorder.record(client, "/api/a", 200, 1).block();
        recorder.record(client, "/api/a", 200, 1).block();
        recorder.record(client, "/api/b", 200, 1).block();
        recorder.record(client, "/api/c", 200, 1).block();

        assertThat(StatsTestSupport.distinctPaths(redisTemplate, client)).isEqualTo(3);
    }

    @Test
    void marksClientAsActive() {
        String client = newClient();

        recorder.record(client, "/api/a", 200, 1).block();

        Double score = redisTemplate.opsForZSet().score("gw:active", client).block();
        assertThat(score).isPositive();
    }

    @Test
    void statsKeysExpire() {
        String client = newClient();

        recorder.record(client, "/api/a", 200, 1).block();

        List<String> keys = redisTemplate.keys("gw:stats:" + client + ":*").collectList().block();
        assertThat(keys).isNotEmpty();
        Duration ttl = redisTemplate.getExpire(keys.get(0)).block();
        assertThat(ttl).isPositive();
    }

    private static String newClient() {
        return "client-" + UUID.randomUUID();
    }
}
