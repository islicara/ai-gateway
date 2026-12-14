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
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ClientQueryTest {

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

    private static String token() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private String createClient(String name, String plan) throws Exception {
        String body = mvc.perform(post("/admin/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"plan\":\"" + plan + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private String issueKey(String clientId) throws Exception {
        return mvc.perform(post("/admin/clients/" + clientId + "/keys"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private String fetch(String path) throws Exception {
        return mvc.perform(get(path)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void listsClientsNewestFirstWithPaging() throws Exception {
        String prefix = "list-" + token();
        createClient(prefix + "-a", "free");
        Thread.sleep(5);
        createClient(prefix + "-b", "pro");
        Thread.sleep(5);
        createClient(prefix + "-c", "free");

        String firstPage = fetch("/admin/clients?query=" + prefix + "&page=0&size=2");
        List<String> firstNames = JsonPath.read(firstPage, "$.items[*].name");
        int totalElements = JsonPath.read(firstPage, "$.totalElements");
        int totalPages = JsonPath.read(firstPage, "$.totalPages");
        String secondPage = fetch("/admin/clients?query=" + prefix + "&page=1&size=2");
        List<String> secondNames = JsonPath.read(secondPage, "$.items[*].name");

        assertThat(firstNames).containsExactly(prefix + "-c", prefix + "-b");
        assertThat(totalElements).isEqualTo(3);
        assertThat(totalPages).isEqualTo(2);
        assertThat(secondNames).containsExactly(prefix + "-a");
    }

    @Test
    void searchIgnoresCase() throws Exception {
        String token = token().toUpperCase();
        createClient("Case-" + token, "free");

        String body = fetch("/admin/clients?query=" + token.toLowerCase());

        List<String> names = JsonPath.read(body, "$.items[*].name");
        assertThat(names).containsExactly("Case-" + token);
    }

    @Test
    void pageSizesOutsideTheAllowedRangeAreRejected() throws Exception {
        mvc.perform(get("/admin/clients?size=101")).andExpect(status().isBadRequest());
        mvc.perform(get("/admin/clients?size=0")).andExpect(status().isBadRequest());
        mvc.perform(get("/admin/clients?page=-1")).andExpect(status().isBadRequest());
    }

    @Test
    void listsThePlansOrderedByRate() throws Exception {
        String body = fetch("/admin/plans");

        List<Integer> free = JsonPath.read(body, "$[?(@.name=='free')].requestsPerMinute");
        List<Integer> pro = JsonPath.read(body, "$[?(@.name=='pro')].requestsPerMinute");
        List<Integer> proBurst = JsonPath.read(body, "$[?(@.name=='pro')].burst");
        assertThat(free).containsExactly(60);
        assertThat(pro).containsExactly(600);
        assertThat(proBurst).containsExactly(200);
    }

    @Test
    void listsKeysWithoutRevealingSecrets() throws Exception {
        String clientId = createClient("keys-" + token(), "pro");
        String issued = issueKey(clientId);
        String rawKey = JsonPath.read(issued, "$.apiKey");
        String keyId = JsonPath.read(issued, "$.keyId");

        String active = fetch("/admin/clients/" + clientId + "/keys");

        List<String> prefixes = JsonPath.read(active, "$[*].prefix");
        assertThat(prefixes).containsExactly(rawKey.substring(0, 10));
        assertThat(active).doesNotContain(rawKey).doesNotContain(ApiKeyGenerator.hash(rawKey));
        assertThat(active).contains("\"revokedAt\":null");

        mvc.perform(delete("/admin/clients/" + clientId + "/keys/" + keyId)).andExpect(status().isNoContent());
        String revoked = fetch("/admin/clients/" + clientId + "/keys");

        assertThat(revoked).doesNotContain("\"revokedAt\":null");
    }

    @Test
    void suspendingAClientRemovesItsKeysFromRedisAndActivatingRestoresThem() throws Exception {
        String clientId = createClient("suspend-" + token(), "pro");
        String rawKey = JsonPath.read(issueKey(clientId), "$.apiKey");
        String redisKey = "gw:key:" + ApiKeyGenerator.hash(rawKey);
        assertThat(redisTemplate.hasKey(redisKey)).isTrue();

        String suspended = mvc.perform(post("/admin/clients/" + clientId + "/suspend"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String suspendedState = JsonPath.read(suspended, "$.status");
        assertThat(suspendedState).isEqualTo("SUSPENDED");
        assertThat(redisTemplate.hasKey(redisKey)).isFalse();
        mvc.perform(post("/admin/clients/" + clientId + "/keys")).andExpect(status().isConflict());

        String activated = mvc.perform(post("/admin/clients/" + clientId + "/activate"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String activeState = JsonPath.read(activated, "$.status");
        assertThat(activeState).isEqualTo("ACTIVE");
        assertThat(redisTemplate.hasKey(redisKey)).isTrue();
        assertThat(redisTemplate.opsForHash().get(redisKey, "rpm")).isEqualTo("600");
        mvc.perform(post("/admin/clients/" + clientId + "/keys")).andExpect(status().isCreated());
    }

    @Test
    void unknownClientsReturn404() throws Exception {
        String unknown = "00000000-0000-0000-0000-000000000000";

        mvc.perform(get("/admin/clients/" + unknown + "/keys")).andExpect(status().isNotFound());
        mvc.perform(post("/admin/clients/" + unknown + "/suspend")).andExpect(status().isNotFound());
        mvc.perform(post("/admin/clients/" + unknown + "/activate")).andExpect(status().isNotFound());
    }
}
