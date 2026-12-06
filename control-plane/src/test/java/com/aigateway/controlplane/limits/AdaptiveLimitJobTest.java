package com.aigateway.controlplane.limits;

import com.aigateway.controlplane.scoring.AnomalyScorer;
import com.aigateway.controlplane.scoring.Baseline;
import com.aigateway.controlplane.scoring.BaselineStore;
import com.aigateway.controlplane.scoring.FeatureVector;
import com.aigateway.controlplane.service.ClientService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers
class AdaptiveLimitJobTest {

    private static final Instant NOW = Instant.parse("2026-12-06T12:00:30Z");

    @TestConfiguration
    static class FixedClockConfiguration {

        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7").withExposedPorts(6379);

    @Autowired
    AdaptiveLimitJob job;

    @Autowired
    ClientService clientService;

    @Autowired
    BaselineStore baselineStore;

    @Autowired
    AnomalyScorer scorer;

    @Autowired
    StringRedisTemplate redisTemplate;

    @Test
    void restrictsRecentlyActiveClientsAndSkipsStaleOrBrokenEntries() {
        UUID active = clientService.createClient("job-active", "free").getId();
        UUID stale = clientService.createClient("job-stale", "free").getId();
        long lastCompleted = NOW.getEpochSecond() / 60 - 1;

        for (UUID id : List.of(active, stale)) {
            baselineStore.save(id, learnedBaseline(lastCompleted - 5));
            TestStats.seedMinute(redisTemplate, id.toString(), lastCompleted, 800, 300);
        }

        long now = NOW.getEpochSecond();
        redisTemplate.opsForZSet().add("gw:active", "not-a-uuid", now);
        redisTemplate.opsForZSet().add("gw:active", "00000000-0000-0000-0000-000000000000", now);
        redisTemplate.opsForZSet().add("gw:active", active.toString(), now);
        redisTemplate.opsForZSet().add("gw:active", stale.toString(), now - 3600);

        job.run();

        assertThat(redisTemplate.opsForHash().get("gw:limit:" + active, "rpm")).isEqualTo("6");
        assertThat(redisTemplate.hasKey("gw:limit:" + stale)).isFalse();
    }

    private Baseline learnedBaseline(long lastMinute) {
        Baseline baseline = Baseline.empty();
        FeatureVector normal = new FeatureVector(100, 0, 0, 3);
        for (int i = 0; i < 20; i++) {
            baseline = scorer.score(normal, baseline).updatedBaseline();
        }
        return baseline.processed(lastMinute, 0.0);
    }
}
