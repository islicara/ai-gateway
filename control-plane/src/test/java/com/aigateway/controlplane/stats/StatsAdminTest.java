package com.aigateway.controlplane.stats;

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
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class StatsAdminTest {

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
    void returnsRecentMinutesOldestFirst() throws Exception {
        String clientId = createClient();
        long currentMinute = Instant.now().getEpochSecond() / 60;
        redisTemplate.opsForHash().putAll("gw:stats:" + clientId + ":" + currentMinute, Map.of(
                "req", "10", "err4xx", "2", "err5xx", "1", "limited", "3", "latency_ms", "500"));
        redisTemplate.opsForHyperLogLog().add("gw:paths:" + clientId + ":" + currentMinute, "/a", "/b", "/c");

        String body = mvc.perform(get("/admin/clients/" + clientId + "/stats?minutes=3"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        List<Integer> requests = JsonPath.read(body, "$[*].requests");
        List<Integer> distinct = JsonPath.read(body, "$[*].distinctPaths");
        List<Integer> latency = JsonPath.read(body, "$[*].averageLatencyMillis");
        List<Number> minutes = JsonPath.read(body, "$[*].minute");

        assertThat(requests).hasSize(3);
        assertThat(requests.stream().mapToInt(Integer::intValue).sum()).isEqualTo(10);
        assertThat(distinct.stream().mapToInt(Integer::intValue).max().getAsInt()).isEqualTo(3);
        assertThat(latency.stream().mapToInt(Integer::intValue).max().getAsInt()).isEqualTo(50);
        assertThat(minutes.stream().map(Number::longValue).toList()).isSorted();
    }

    @Test
    void unknownClientReturns404() throws Exception {
        mvc.perform(get("/admin/clients/00000000-0000-0000-0000-000000000000/stats"))
                .andExpect(status().isNotFound());
    }

    @Test
    void minutesOutsideAllowedRangeAreRejected() throws Exception {
        String clientId = createClient();

        mvc.perform(get("/admin/clients/" + clientId + "/stats?minutes=0"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/admin/clients/" + clientId + "/stats?minutes=61"))
                .andExpect(status().isBadRequest());
    }

    private String createClient() throws Exception {
        String body = mvc.perform(post("/admin/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"stats-test\",\"plan\":\"free\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }
}
