package com.aigateway.controlplane.limits;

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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ScoreHistoryTest {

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
    void recordsOneEntryPerScoredMinuteWithTheLimitFactor() throws Exception {
        String clientId = createClient();
        long base = currentMinute() - 60;
        for (int i = 0; i < 12; i++) {
            TestStats.seedMinute(redisTemplate, clientId, base + i, 100, 3);
            refresh(clientId, base + i);
        }
        TestStats.seedMinute(redisTemplate, clientId, base + 12, 800, 300);
        refresh(clientId, base + 12);

        String body = history(clientId, 180);

        List<Number> minutes = JsonPath.read(body, "$[*].minute");
        List<Number> factors = JsonPath.read(body, "$[*].factor");
        List<Number> scores = JsonPath.read(body, "$[*].score");
        List<Boolean> warmingUp = JsonPath.read(body, "$[*].warmingUp");
        assertThat(minutes).hasSize(13);
        assertThat(minutes.stream().map(Number::longValue).toList()).isSorted();
        assertThat(warmingUp.get(0)).isTrue();
        assertThat(warmingUp.get(12)).isFalse();
        assertThat(factors.get(0).doubleValue()).isEqualTo(1.0);
        assertThat(factors.get(12).doubleValue()).isCloseTo(0.1, within(0.001));
        assertThat(scores.get(12).doubleValue()).isGreaterThan(0.9);
    }

    @Test
    void refreshingTheSameMinuteAgainDoesNotDuplicateEntries() throws Exception {
        String clientId = createClient();
        long base = currentMinute() - 60;
        for (int i = 0; i < 3; i++) {
            TestStats.seedMinute(redisTemplate, clientId, base + i, 100, 3);
            refresh(clientId, base + i);
        }

        refresh(clientId, base + 2);

        List<Number> minutes = JsonPath.read(history(clientId, 180), "$[*].minute");
        assertThat(minutes).hasSize(3);
    }

    @Test
    void windowsOutsideTheAllowedRangeAreRejected() throws Exception {
        String clientId = createClient();

        mvc.perform(get("/admin/clients/" + clientId + "/score-history?minutes=0")).andExpect(status().isBadRequest());
        mvc.perform(get("/admin/clients/" + clientId + "/score-history?minutes=181")).andExpect(status().isBadRequest());
    }

    @Test
    void anUnknownClientReturns404() throws Exception {
        mvc.perform(get("/admin/clients/00000000-0000-0000-0000-000000000000/score-history"))
                .andExpect(status().isNotFound());
    }

    private String history(String clientId, int minutes) throws Exception {
        return mvc.perform(get("/admin/clients/" + clientId + "/score-history?minutes=" + minutes))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private void refresh(String clientId, long minute) throws Exception {
        mvc.perform(post("/admin/clients/" + clientId + "/limit/refresh?minute=" + minute))
                .andExpect(status().isOk());
    }

    private String createClient() throws Exception {
        String body = mvc.perform(post("/admin/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"history-test\",\"plan\":\"free\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private static long currentMinute() {
        return Instant.now().getEpochSecond() / 60;
    }
}
