package com.aigateway.gateway.auth;

import java.util.Map;

/** The authenticated caller, built from the gw:key:{hash} entry in Redis. */
public record ClientIdentity(String clientId, String plan, int rpm, int burst) {

    public static final String ATTRIBUTE = "gateway.client";

    public static ClientIdentity fromRedis(Map<String, String> entry) {
        return new ClientIdentity(
                require(entry, "clientId"),
                require(entry, "plan"),
                Integer.parseInt(require(entry, "rpm")),
                Integer.parseInt(require(entry, "burst")));
    }

    private static String require(Map<String, String> entry, String field) {
        String value = entry.get(field);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Redis key entry is missing field: " + field);
        }
        return value;
    }
}
