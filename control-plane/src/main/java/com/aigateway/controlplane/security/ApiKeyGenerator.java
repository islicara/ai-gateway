package com.aigateway.controlplane.security;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

@Component
public class ApiKeyGenerator {

    public record GeneratedKey(String rawKey, String prefix, String hash) {}

    private static final SecureRandom RANDOM = new SecureRandom();

    public GeneratedKey generate() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = "gw_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        return new GeneratedKey(raw, raw.substring(0, 10), hash(raw));
    }

    public static String hash(String rawKey) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(rawKey.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
