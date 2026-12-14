package com.aigateway.controlplane.api;

import com.aigateway.controlplane.security.ApiKeyGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class OpenApiTest {

    private static final String TOKEN = "adm_openapi_test_token";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7").withExposedPorts(6379);

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("admin.auth.enabled", () -> "true");
        registry.add("admin.auth.hashes", () -> ApiKeyGenerator.hash(TOKEN));
        registry.add("springdoc.api-docs.path", () -> "/admin/api-docs");
    }

    @Autowired
    MockMvc mvc;

    @Test
    void theDocumentIsProtectedByTheAdminToken() throws Exception {
        mvc.perform(get("/admin/api-docs")).andExpect(status().isUnauthorized());
        mvc.perform(get("/admin/api-docs").header("Authorization", "Bearer wrong")).andExpect(status().isUnauthorized());
    }

    @Test
    void theDocumentDescribesTheAdminEndpoints() throws Exception {
        String body = mvc.perform(get("/admin/api-docs").header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(body).contains("\"openapi\"");
        assertThat(body).contains("/admin/clients");
        assertThat(body).contains("/admin/clients/{id}/suspend");
        assertThat(body).contains("/admin/clients/{id}/score-history");
        assertThat(body).contains("/admin/overview");
        assertThat(body).contains("/admin/plans");
    }

    @Test
    void theDefaultDocumentationPathIsNotServed() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
    }
}
