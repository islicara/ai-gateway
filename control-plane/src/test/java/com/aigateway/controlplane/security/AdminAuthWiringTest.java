package com.aigateway.controlplane.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AdminAuthWiringTest {

    private static final String TOKEN = "adm_wiring_test_token";
    private static final String UNKNOWN_CLIENT = "00000000-0000-0000-0000-000000000000";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7").withExposedPorts(6379);

    @DynamicPropertySource
    static void adminAuth(DynamicPropertyRegistry registry) {
        registry.add("admin.auth.enabled", () -> "true");
        registry.add("admin.auth.hashes", () -> ApiKeyGenerator.hash(TOKEN));
    }

    @Autowired
    MockMvc mvc;

    @Test
    void adminEndpointsRequireTheToken() throws Exception {
        String path = "/admin/clients/" + UNKNOWN_CLIENT + "/stats";

        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header("Authorization", "Bearer wrong")).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header("Authorization", "Bearer " + TOKEN)).andExpect(status().isNotFound());
    }

    @Test
    void writingEndpointsAreProtectedToo() throws Exception {
        mvc.perform(post("/admin/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"intruder\",\"plan\":\"pro\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/admin/clients/" + UNKNOWN_CLIENT + "/keys")).andExpect(status().isUnauthorized());
        mvc.perform(post("/admin/clients/" + UNKNOWN_CLIENT + "/score")).andExpect(status().isUnauthorized());
        mvc.perform(post("/admin/clients/" + UNKNOWN_CLIENT + "/limit/refresh")).andExpect(status().isUnauthorized());
    }
}
