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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AdaptiveLimitTest {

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
    void tightensAfterABurstThenRecoversGradually() throws Exception {
        String clientId = createClient();
        long base = currentMinute() - 60;
        warmUp(clientId, base);

        TestStats.seedMinute(redisTemplate, clientId, base + 12, 800, 300);
        String burst = refresh(clientId, base + 12);

        boolean restricted = JsonPath.read(burst, "$.restricted");
        assertThat(restricted).isTrue();
        assertThat(number(burst, "$.effectiveRequestsPerMinute")).isEqualTo(6.0);
        assertThat(number(burst, "$.effectiveBurst")).isEqualTo(2.0);
        String key = "gw:limit:" + clientId;
        assertThat(redisTemplate.opsForHash().get(key, "rpm")).isEqualTo("6");
        assertThat(redisTemplate.opsForHash().get(key, "burst")).isEqualTo("2");
        assertThat(redisTemplate.getExpire(key)).isPositive();

        double previous = number(burst, "$.factor");
        for (int i = 13; i <= 21; i++) {
            TestStats.seedMinute(redisTemplate, clientId, base + i, 100, 3);
            String body = refresh(clientId, base + i);
            double factor = number(body, "$.factor");
            assertThat(factor).isCloseTo(Math.min(1.0, previous + 0.1), within(0.001));
            previous = factor;
        }

        String cleared = get("/admin/clients/" + clientId + "/limit");
        boolean stillRestricted = JsonPath.read(cleared, "$.restricted");
        assertThat(stillRestricted).isFalse();
        assertThat(number(cleared, "$.effectiveRequestsPerMinute")).isEqualTo(60.0);
        assertThat(redisTemplate.hasKey(key)).isFalse();
    }

    @Test
    void refreshingTheSameMinuteTwiceChangesNothing() throws Exception {
        String clientId = createClient();
        long base = currentMinute() - 60;
        warmUp(clientId, base);
        TestStats.seedMinute(redisTemplate, clientId, base + 12, 800, 300);
        refresh(clientId, base + 12);

        String again = refresh(clientId, base + 12);

        String action = JsonPath.read(again, "$.action");
        assertThat(action).isEqualTo("UNCHANGED");
        assertThat(number(again, "$.factor")).isCloseTo(0.1, within(0.001));
    }

    @Test
    void aMinuteScoredManuallyFirstIsStillApplied() throws Exception {
        String clientId = createClient();
        long base = currentMinute() - 60;
        warmUp(clientId, base);
        TestStats.seedMinute(redisTemplate, clientId, base + 12, 800, 300);
        mvc.perform(post("/admin/clients/" + clientId + "/score?minute=" + (base + 12)))
                .andExpect(status().isOk());

        String body = refresh(clientId, base + 12);

        boolean restricted = JsonPath.read(body, "$.restricted");
        assertThat(restricted).isTrue();
    }

    @Test
    void reportsThePlanLimitsWhenNothingIsAdjusted() throws Exception {
        String clientId = createClient();

        String body = get("/admin/clients/" + clientId + "/limit");

        boolean restricted = JsonPath.read(body, "$.restricted");
        assertThat(restricted).isFalse();
        assertThat(number(body, "$.planRequestsPerMinute")).isEqualTo(60.0);
        assertThat(number(body, "$.effectiveRequestsPerMinute")).isEqualTo(60.0);
        assertThat(number(body, "$.factor")).isEqualTo(1.0);
    }

    private void warmUp(String clientId, long base) throws Exception {
        for (int i = 0; i < 12; i++) {
            TestStats.seedMinute(redisTemplate, clientId, base + i, 100, 3);
            String body = refresh(clientId, base + i);
            boolean restricted = JsonPath.read(body, "$.restricted");
            assertThat(restricted).isFalse();
        }
    }

    private String refresh(String clientId, long minute) throws Exception {
        return mvc.perform(post("/admin/clients/" + clientId + "/limit/refresh?minute=" + minute))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private String get(String path) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(path))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private String createClient() throws Exception {
        String body = mvc.perform(post("/admin/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"limit-test\",\"plan\":\"free\"}"))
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
