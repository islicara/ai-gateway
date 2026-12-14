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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class OverviewTest {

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
    void countsClientsAndKeysOfActiveClients() throws Exception {
        String before = overview();

        String active = createClient("overview-" + token());
        String suspended = createClient("overview-" + token());
        mvc.perform(post("/admin/clients/" + active + "/keys")).andExpect(status().isCreated());
        mvc.perform(post("/admin/clients/" + suspended + "/keys")).andExpect(status().isCreated());
        mvc.perform(post("/admin/clients/" + suspended + "/suspend")).andExpect(status().isOk());
        String after = overview();

        assertThat(number(after, "$.clients") - number(before, "$.clients")).isEqualTo(2);
        assertThat(number(after, "$.activeClients") - number(before, "$.activeClients")).isEqualTo(1);
        assertThat(number(after, "$.suspendedClients") - number(before, "$.suspendedClients")).isEqualTo(1);
        assertThat(number(after, "$.activeKeys") - number(before, "$.activeKeys")).isEqualTo(1);
    }

    @Test
    void listsRestrictedClientsWithTheirNamesAndFactors() throws Exception {
        String name = "overview-" + token();
        String clientId = createClient(name);
        long base = currentMinute() - 60;
        for (int i = 0; i < 12; i++) {
            TestStats.seedMinute(redisTemplate, clientId, base + i, 100, 3);
            refresh(clientId, base + i);
        }
        TestStats.seedMinute(redisTemplate, clientId, base + 12, 800, 300);
        refresh(clientId, base + 12);

        String body = overview();

        List<Number> factors = JsonPath.read(body, "$.restrictedClients[?(@.name=='" + name + "')].factor");
        List<Integer> rates = JsonPath.read(body, "$.restrictedClients[?(@.name=='" + name + "')].requestsPerMinute");
        assertThat(factors).hasSize(1);
        assertThat(factors.get(0).doubleValue()).isCloseTo(0.1, within(0.001));
        assertThat(rates).containsExactly(6);
    }

    @Test
    void countsClientsTheGatewayHasSeenRecently() throws Exception {
        String before = overview();
        String clientId = createClient("overview-" + token());

        redisTemplate.opsForZSet().add("gw:active", clientId, Instant.now().getEpochSecond());
        String after = overview();

        assertThat(number(after, "$.recentlyActiveClients") - number(before, "$.recentlyActiveClients"))
                .isGreaterThanOrEqualTo(1);
    }

    private String overview() throws Exception {
        return mvc.perform(get("/admin/overview")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private void refresh(String clientId, long minute) throws Exception {
        mvc.perform(post("/admin/clients/" + clientId + "/limit/refresh?minute=" + minute))
                .andExpect(status().isOk());
    }

    private String createClient(String name) throws Exception {
        String body = mvc.perform(post("/admin/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"plan\":\"free\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private static String token() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private static long currentMinute() {
        return Instant.now().getEpochSecond() / 60;
    }

    private static long number(String json, String path) {
        Number value = JsonPath.read(json, path);
        return value.longValue();
    }
}
