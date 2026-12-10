package com.aigateway.gateway.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

public class FailedAuthTracker {

    public record Outcome(boolean locked, boolean newlyLocked, Duration retryAfter) {}

    private static final Outcome NOT_LOCKED = new Outcome(false, false, Duration.ZERO);

    private static final class State {
        Instant windowStart;
        int failures;
        Instant lockedUntil;

        State(Instant windowStart) {
            this.windowStart = windowStart;
        }
    }

    private final int failureLimit;
    private final Duration failureWindow;
    private final Duration lockDuration;
    private final Clock clock;
    private final Map<String, State> states;

    public FailedAuthTracker(int failureLimit, Duration failureWindow, Duration lockDuration,
                             int maxTrackedAddresses, Clock clock) {
        this.failureLimit = failureLimit;
        this.failureWindow = failureWindow;
        this.lockDuration = lockDuration;
        this.clock = clock;
        this.states = new LinkedHashMap<String, State>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, State> eldest) {
                return size() > maxTrackedAddresses;
            }
        };
    }

    public synchronized Outcome recordFailure(String address) {
        if (failureLimit <= 0) {
            return NOT_LOCKED;
        }
        Instant now = clock.instant();
        State state = states.get(address);
        if (state == null) {
            state = new State(now);
            states.put(address, state);
        }

        if (state.lockedUntil != null) {
            if (now.isBefore(state.lockedUntil)) {
                return new Outcome(true, false, Duration.between(now, state.lockedUntil));
            }
            state.lockedUntil = null;
            state.failures = 0;
            state.windowStart = now;
        }
        if (!now.isBefore(state.windowStart.plus(failureWindow))) {
            state.failures = 0;
            state.windowStart = now;
        }

        state.failures++;
        if (state.failures >= failureLimit) {
            state.lockedUntil = now.plus(lockDuration);
            return new Outcome(true, true, lockDuration);
        }
        return NOT_LOCKED;
    }

    public synchronized int trackedAddresses() {
        return states.size();
    }
}
