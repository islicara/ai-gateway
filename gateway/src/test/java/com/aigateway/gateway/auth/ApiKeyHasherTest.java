package com.aigateway.gateway.auth;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ApiKeyHasherTest {

    @Test
    void matchesKnownSha256Vector() {
        assertThat(ApiKeyHasher.sha256Hex("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void parsesIdentityFromRedisEntry() {
        ClientIdentity identity = ClientIdentity.fromRedis(
                Map.of("clientId", "c1", "plan", "pro", "rpm", "600", "burst", "200"));

        assertThat(identity).isEqualTo(new ClientIdentity("c1", "pro", 600, 200));
    }

    @Test
    void rejectsIncompleteEntry() {
        assertThatThrownBy(() -> ClientIdentity.fromRedis(Map.of("clientId", "c1")))
                .isInstanceOf(IllegalStateException.class);
    }
}
