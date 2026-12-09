package com.aigateway.gateway.resilience;

import java.time.Clock;
import java.util.concurrent.atomic.AtomicLong;

public class LogThrottle {

    private final long intervalMillis;
    private final Clock clock;
    private final AtomicLong last = new AtomicLong(Long.MIN_VALUE);

    public LogThrottle(long intervalMillis, Clock clock) {
        this.intervalMillis = intervalMillis;
        this.clock = clock;
    }

    public boolean tryAcquire() {
        long now = clock.millis();
        long previous = last.get();
        if (previous != Long.MIN_VALUE && now - previous < intervalMillis) {
            return false;
        }
        return last.compareAndSet(previous, now);
    }
}
