package com.aigateway.controlplane.api;

import com.aigateway.controlplane.security.ApiKeyGenerator;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ClientAdminTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7").withExposedPorts(6379);

    @Autowired MockMvc mvc;
    @Autowired StringRedisTemplate redisTemplate;

    @Test
    void createClientIssueKeyAndRevoke() throws Exception {
        MvcResult created = mvc.perform(post("/admin/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"acme\",\"plan\":\"pro\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String clientId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        MvcResult issued = mvc.perform(post("/admin/clients/" + clientId + "/keys"))
                .andExpect(status().isCreated())
                .andReturn();
        String body = issued.getResponse().getContentAsString();
        String apiKey = JsonPath.read(body, "$.apiKey");
        String keyId = JsonPath.read(body, "$.keyId");

        String redisKey = "gw:key:" + ApiKeyGenerator.hash(apiKey);
        Map<Object, Object> entry = redisTemplate.opsForHash().entries(redisKey);
        assertThat(entry)
                .containsEntry("clientId", clientId)
                .containsEntry("plan", "pro")
                .containsEntry("rpm", "600")
                .containsEntry("burst", "200");

        mvc.perform(delete("/admin/clients/" + clientId + "/keys/" + keyId))
                .andExpect(status().isNoContent());
        assertThat(redisTemplate.hasKey(redisKey)).isFalse();
    }

    @Test
    void unknownPlanIsRejected() throws Exception {
        mvc.perform(post("/admin/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"acme\",\"plan\":\"nope\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void blankNameIsRejected() throws Exception {
        mvc.perform(post("/admin/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"plan\":\"free\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void issuingKeyForUnknownClientReturns404() throws Exception {
        mvc.perform(post("/admin/clients/00000000-0000-0000-0000-000000000000/keys"))
                .andExpect(status().isNotFound());
    }
}
