package com.aigateway.gateway.resilience;

public class RedisUnavailableException extends RuntimeException {

    public RedisUnavailableException() {
        super("Redis is unavailable (circuit open)", null, false, false);
    }
}
