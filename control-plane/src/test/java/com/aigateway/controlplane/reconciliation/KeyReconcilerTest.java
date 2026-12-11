package com.aigateway.controlplane.reconciliation;

import com.aigateway.controlplane.domain.ApiKey;
import com.aigateway.controlplane.redis.ApiKeyRedisPublisher;
import com.aigateway.controlplane.repository.ApiKeyRepository;
import com.aigateway.controlplane.security.ApiKeyGenerator;
import com.aigateway.controlplane.service.ClientService;
import com.jayway.jsonpath.JsonPath;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class KeyReconcilerTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7").withExposedPorts(6379);

    @Autowired
    ClientService clientService;

    @Autowired
    KeyReconciler reconciler;

    @Autowired
    ApiKeyRepository apiKeys;

    @Autowired
    ApiKeyRedisPublisher publisher;

    @Autowired
    StringRedisTemplate redisTemplate;

    @Autowired
    MeterRegistry registry;

    @Autowired
    MockMvc mvc;

    private record Issued(UUID keyId, String redisKey) {}

    private Issued issue(String plan) {
        UUID clientId = clientService.createClient("reconcile-test", plan).getId();
        ClientService.IssuedKey key = clientService.issueKey(clientId);
        return new Issued(key.keyId(), "gw:key:" + ApiKeyGenerator.hash(key.rawKey()));
    }

    private void putOrphan(String redisKey) {
        redisTemplate.opsForHash().putAll(redisKey,
                Map.of("clientId", "ghost", "plan", "free", "rpm", "60", "burst", "20"));
    }

    @Test
    void restoresAKeyThatIsMissingFromRedis() {
        Issued issued = issue("pro");
        redisTemplate.delete(issued.redisKey());

        ReconciliationReport report = reconciler.reconcile();

        assertThat(redisTemplate.hasKey(issued.redisKey())).isTrue();
        assertThat(redisTemplate.opsForHash().get(issued.redisKey(), "plan")).isEqualTo("pro");
        assertThat(redisTemplate.opsForHash().get(issued.redisKey(), "rpm")).isEqualTo("600");
        assertThat(redisTemplate.opsForHash().get(issued.redisKey(), "burst")).isEqualTo("200");
        assertThat(report.republished()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void repairsAKeyWhoseFieldsDiverged() {
        Issued issued = issue("pro");
        redisTemplate.opsForHash().put(issued.redisKey(), "rpm", "1");

        reconciler.reconcile();

        assertThat(redisTemplate.opsForHash().get(issued.redisKey(), "rpm")).isEqualTo("600");
    }

    @Test
    void removesAKeyThatWasRevokedInTheDatabaseButNotInRedis() {
        Issued issued = issue("free");
        ApiKey entity = apiKeys.findById(issued.keyId()).orElseThrow();
        entity.setRevokedAt(Instant.now());
        apiKeys.save(entity);
        assertThat(redisTemplate.hasKey(issued.redisKey())).isTrue();

        ReconciliationReport report = reconciler.reconcile();

        assertThat(redisTemplate.hasKey(issued.redisKey())).isFalse();
        assertThat(report.removed()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void removesEntriesThatHaveNoDatabaseRow() {
        String orphan = "gw:key:" + "f".repeat(64);
        putOrphan(orphan);

        ReconciliationReport report = reconciler.reconcile();

        assertThat(redisTemplate.hasKey(orphan)).isFalse();
        assertThat(report.removed()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void aSecondRunFindsNothingToRepair() {
        issue("pro");
        reconciler.reconcile();

        ReconciliationReport second = reconciler.reconcile();

        assertThat(second.republished()).isZero();
        assertThat(second.removed()).isZero();
        assertThat(second.alreadyCorrect()).isEqualTo(second.activeKeys());
    }

    @Test
    void removalsPerRunAreCapped() {
        KeyReconciler capped = new KeyReconciler(apiKeys, redisTemplate, publisher,
                new ReconciliationProperties(true, true, 2, false), registry);
        List<String> orphans = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            String orphan = "gw:key:" + String.valueOf(i).repeat(64);
            orphans.add(orphan);
            putOrphan(orphan);
        }

        ReconciliationReport report = capped.reconcile();

        assertThat(report.removed()).isEqualTo(2);
        assertThat(report.removalCapReached()).isTrue();
        reconciler.reconcile();
        for (String orphan : orphans) {
            assertThat(redisTemplate.hasKey(orphan)).isFalse();
        }
    }

    @Test
    void orphanRemovalCanBeSwitchedOffWithoutLosingTheRepairs() {
        Issued issued = issue("free");
        redisTemplate.delete(issued.redisKey());
        String orphan = "gw:key:" + "e".repeat(64);
        putOrphan(orphan);
        KeyReconciler keepOrphans = new KeyReconciler(apiKeys, redisTemplate, publisher,
                new ReconciliationProperties(true, false, 1000, false), registry);

        ReconciliationReport report = keepOrphans.reconcile();

        assertThat(redisTemplate.hasKey(issued.redisKey())).isTrue();
        assertThat(redisTemplate.hasKey(orphan)).isTrue();
        assertThat(report.removed()).isZero();
        redisTemplate.delete(orphan);
    }

    @Test
    void theAdminEndpointRunsTheReconciliationAndReturnsTheReport() throws Exception {
        Issued issued = issue("pro");
        redisTemplate.delete(issued.redisKey());

        String body = mvc.perform(post("/admin/reconcile"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        int republished = JsonPath.read(body, "$.republished");
        assertThat(republished).isGreaterThanOrEqualTo(1);
        assertThat(redisTemplate.hasKey(issued.redisKey())).isTrue();
    }
}
