package com.aigateway.gateway.resilience;

import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

public class RedisGuard {

    private final CircuitBreaker breaker;

    public RedisGuard(CircuitBreaker breaker) {
        this.breaker = breaker;
    }

    public <T> Mono<T> protect(Mono<T> call, Duration timeout) {
        return Mono.defer(() -> {
            if (!breaker.tryAcquirePermission()) {
                return Mono.error(new RedisUnavailableException());
            }
            AtomicBoolean finished = new AtomicBoolean();
            return call.timeout(timeout)
                    .doOnSuccess(value -> {
                        if (finished.compareAndSet(false, true)) {
                            breaker.onSuccess();
                        }
                    })
                    .doOnError(error -> {
                        if (finished.compareAndSet(false, true)) {
                            breaker.onFailure();
                        }
                    })
                    .doOnCancel(() -> {
                        if (finished.compareAndSet(false, true)) {
                            breaker.onCancel();
                        }
                    });
        });
    }

    public CircuitBreaker.State state() {
        return breaker.state();
    }
}
