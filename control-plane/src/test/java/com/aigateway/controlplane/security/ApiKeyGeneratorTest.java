package com.aigateway.controlplane.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ApiKeyGeneratorTest {

    private final ApiKeyGenerator generator = new ApiKeyGenerator();

    @Test
    void generatesKeyWithPrefixAndMatchingHash() {
        var key = generator.generate();

        assertThat(key.rawKey()).startsWith("gw_");
        assertThat(key.prefix()).isEqualTo(key.rawKey().substring(0, 10));
        assertThat(key.hash()).hasSize(64).matches("[0-9a-f]+");
        assertThat(ApiKeyGenerator.hash(key.rawKey())).isEqualTo(key.hash());
    }

    @Test
    void generatedKeysAreUnique() {
        assertThat(generator.generate().rawKey()).isNotEqualTo(generator.generate().rawKey());
    }

    @Test
    void hashIsDeterministic() {
        assertThat(ApiKeyGenerator.hash("abc")).isEqualTo(ApiKeyGenerator.hash("abc"));
    }
}
