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
class OverloadScoringTest {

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
    void sustainedOverloadIsCaughtDuringWarmup() throws Exception {
        String clientId = createClient();
        long base = currentMinute() - 30;
        for (int i = 0; i < 3; i++) {
            seedMinute(clientId, base + i, 300);
        }

        String first = score(clientId, base);
        String second = score(clientId, base + 1);
        String third = score(clientId, base + 2);

        boolean firstOverloaded = JsonPath.read(first, "$.overloaded");
        boolean secondOverloaded = JsonPath.read(second, "$.overloaded");
        boolean thirdOverloaded = JsonPath.read(third, "$.overloaded");
        boolean warmingUp = JsonPath.read(third, "$.warmingUp");
        boolean frozen = JsonPath.read(third, "$.baselineFrozen");
        assertThat(firstOverloaded).isFalse();
        assertThat(secondOverloaded).isFalse();
        assertThat(thirdOverloaded).isTrue();
        assertThat(warmingUp).isTrue();
        assertThat(frozen).isTrue();
        assertThat(number(third, "$.score")).isEqualTo(1.0);
    }

    @Test
    void aBusyClientBelowTwiceThePlanIsNotOverloaded() throws Exception {
        String clientId = createClient();
        long base = currentMinute() - 30;
        for (int i = 0; i < 3; i++) {
            seedMinute(clientId, base + i, 100);
        }

        score(clientId, base);
        score(clientId, base + 1);
        String third = score(clientId, base + 2);

        boolean overloaded = JsonPath.read(third, "$.overloaded");
        assertThat(overloaded).isFalse();
        assertThat(number(third, "$.score")).isEqualTo(0.0);
    }

    private String score(String clientId, long minute) throws Exception {
        return mvc.perform(post("/admin/clients/" + clientId + "/score?minute=" + minute))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private void seedMinute(String clientId, long minute, int requests) {
        redisTemplate.opsForHash().putAll("gw:stats:" + clientId + ":" + minute, Map.of(
                "req", String.valueOf(requests),
                "err4xx", "0",
                "err5xx", "0",
                "limited", "0",
                "latency_ms", String.valueOf(requests * 10)));
        String[] paths = IntStream.range(0, 3).mapToObj(i -> "/p" + i).toArray(String[]::new);
        redisTemplate.opsForHyperLogLog().add("gw:paths:" + clientId + ":" + minute, paths);
    }

    private String createClient() throws Exception {
        String body = mvc.perform(post("/admin/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"overload-test\",\"plan\":\"free\"}"))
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
