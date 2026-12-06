package com.aigateway.controlplane.scoring;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ScoringAdminTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7").withExposedPorts(6379);

    @Autowired
    MockMvc mvc;

    @Autowired
    StringRedisTemplate redisTemplate;

    @Test
    void learnsBaselineThenFlagsBurstAndRecovers() throws Exception {
        String clientId = createClient();
        long base = currentMinute() - 40;

        for (int i = 0; i < 12; i++) {
            seedMinute(clientId, base + i, 100, 0, 0, 3);
            String body = score(clientId, base + i);
            boolean warmingUp = JsonPath.read(body, "$.warmingUp");
            assertThat(warmingUp).isEqualTo(i < 10);
            assertThat(number(body, "$.score")).isEqualTo(0.0);
        }

        seedMinute(clientId, base + 12, 800, 0, 0, 300);
        String burst = score(clientId, base + 12);
        boolean frozen = JsonPath.read(burst, "$.baselineFrozen");
        assertThat(number(burst, "$.score")).isGreaterThan(0.9);
        assertThat(frozen).isTrue();
        assertThat(number(burst, "$.features.requests.zScore")).isGreaterThan(10.0);

        seedMinute(clientId, base + 13, 100, 0, 0, 3);
        String recovered = score(clientId, base + 13);
        boolean stillFrozen = JsonPath.read(recovered, "$.baselineFrozen");
        assertThat(number(recovered, "$.score")).isEqualTo(0.0);
        assertThat(stillFrozen).isFalse();
    }

    @Test
    void scoringTheSameMinuteTwiceReturnsTheStoredResult() throws Exception {
        String clientId = createClient();
        long minute = currentMinute() - 5;
        seedMinute(clientId, minute, 100, 0, 0, 3);

        String first = score(clientId, minute);
        String second = score(clientId, minute);

        boolean alreadyProcessed = JsonPath.read(second, "$.alreadyProcessed");
        assertThat(alreadyProcessed).isTrue();
        assertThat(number(second, "$.score")).isEqualTo(number(first, "$.score"));
        assertThat(number(second, "$.observations")).isEqualTo(number(first, "$.observations"));
    }

    @Test
    void currentAndFutureMinutesAreRejected() throws Exception {
        String clientId = createClient();

        mvc.perform(post("/admin/clients/" + clientId + "/score?minute=" + currentMinute()))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/admin/clients/" + clientId + "/score?minute=" + (currentMinute() + 5)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void defaultsToTheLastCompletedMinute() throws Exception {
        String clientId = createClient();
        long before = currentMinute();

        String body = mvc.perform(post("/admin/clients/" + clientId + "/score"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(number(body, "$.minute")).isBetween((double) (before - 1), (double) before);
    }

    @Test
    void unknownClientReturns404() throws Exception {
        mvc.perform(post("/admin/clients/00000000-0000-0000-0000-000000000000/score"))
                .andExpect(status().isNotFound());
    }

    @Test
    void baselineIsPersistedWithExpiry() throws Exception {
        String clientId = createClient();
        long minute = currentMinute() - 3;
        seedMinute(clientId, minute, 100, 0, 0, 3);

        score(clientId, minute);

        String key = "gw:baseline:" + clientId;
        assertThat(redisTemplate.hasKey(key)).isTrue();
        Long ttl = redisTemplate.getExpire(key);
        assertThat(ttl).isPositive();
    }

    private String score(String clientId, long minute) throws Exception {
        return mvc.perform(post("/admin/clients/" + clientId + "/score?minute=" + minute))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private void seedMinute(String clientId, long minute, int requests, int clientErrors, int rateLimited,
                            int distinctPaths) {
        redisTemplate.opsForHash().putAll("gw:stats:" + clientId + ":" + minute, Map.of(
                "req", String.valueOf(requests),
                "err4xx", String.valueOf(clientErrors),
                "err5xx", "0",
                "limited", String.valueOf(rateLimited),
                "latency_ms", String.valueOf(requests * 10)));
        String[] paths = IntStream.range(0, distinctPaths).mapToObj(i -> "/p" + i).toArray(String[]::new);
        redisTemplate.opsForHyperLogLog().add("gw:paths:" + clientId + ":" + minute, paths);
    }

    private String createClient() throws Exception {
        String body = mvc.perform(post("/admin/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"scoring-test\",\"plan\":\"free\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private static long currentMinute() {
        return Instant.now().getEpochSecond() / 60;
    }

    private static double number(String json, String path) {
        Number value = JsonPath.read(json, path);
        return value.doubleValue();
    }
}
