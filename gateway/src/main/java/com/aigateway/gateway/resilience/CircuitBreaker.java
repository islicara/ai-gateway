package com.aigateway.gateway.resilience;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;

public class CircuitBreaker {

    public enum State {
        CLOSED(0),
        HALF_OPEN(1),
        OPEN(2);

        private final int code;

        State(int code) {
            this.code = code;
        }

        public int code() {
            return code;
        }
    }

    private final int windowSize;
    private final int minimumCalls;
    private final double failureRateThreshold;
    private final Duration openDuration;
    private final int halfOpenCalls;
    private final Clock clock;
    private final boolean[] window;

    private int windowCount;
    private int windowIndex;
    private int windowFailures;
    private State state = State.CLOSED;
    private Instant openedAt = Instant.EPOCH;
    private int halfOpenInFlight;
    private int halfOpenSuccesses;

    public CircuitBreaker(int windowSize, int minimumCalls, double failureRateThreshold, Duration openDuration,
                          int halfOpenCalls, Clock clock) {
        this.windowSize = windowSize;
        this.minimumCalls = minimumCalls;
        this.failureRateThreshold = failureRateThreshold;
        this.openDuration = openDuration;
        this.halfOpenCalls = halfOpenCalls;
        this.clock = clock;
        this.window = new boolean[windowSize];
    }

    public synchronized boolean tryAcquirePermission() {
        switch (state) {
            case CLOSED:
                return true;
            case OPEN:
                if (clock.instant().isBefore(openedAt.plus(openDuration))) {
                    return false;
                }
                state = State.HALF_OPEN;
                halfOpenInFlight = 1;
                halfOpenSuccesses = 0;
                return true;
            default:
                if (halfOpenInFlight >= halfOpenCalls) {
                    return false;
                }
                halfOpenInFlight++;
                return true;
        }
    }

    public synchronized void onSuccess() {
        if (state == State.CLOSED) {
            record(false);
        } else if (state == State.HALF_OPEN) {
            halfOpenInFlight = Math.max(0, halfOpenInFlight - 1);
            halfOpenSuccesses++;
            if (halfOpenSuccesses >= halfOpenCalls) {
                close();
            }
        }
    }

    public synchronized void onFailure() {
        if (state == State.CLOSED) {
            record(true);
            if (windowCount >= minimumCalls && failureRate() >= failureRateThreshold) {
                open();
            }
        } else if (state == State.HALF_OPEN) {
            open();
        }
    }

    public synchronized void onCancel() {
        if (state == State.HALF_OPEN) {
            halfOpenInFlight = Math.max(0, halfOpenInFlight - 1);
        }
    }

    public synchronized State state() {
        return state;
    }

    public synchronized Duration retryAfter() {
        if (state != State.OPEN) {
            return Duration.ZERO;
        }
        Duration remaining = Duration.between(clock.instant(), openedAt.plus(openDuration));
        return remaining.isNegative() ? Duration.ZERO : remaining;
    }

    private void record(boolean failure) {
        if (windowCount == windowSize) {
            if (window[windowIndex]) {
                windowFailures--;
            }
        } else {
            windowCount++;
        }
        window[windowIndex] = failure;
        if (failure) {
            windowFailures++;
        }
        windowIndex = (windowIndex + 1) % windowSize;
    }

    private double failureRate() {
        return windowCount == 0 ? 0.0 : (double) windowFailures / windowCount;
    }

    private void open() {
        state = State.OPEN;
        openedAt = clock.instant();
        halfOpenInFlight = 0;
        halfOpenSuccesses = 0;
    }

    private void close() {
        state = State.CLOSED;
        Arrays.fill(window, false);
        windowCount = 0;
        windowIndex = 0;
        windowFailures = 0;
        halfOpenInFlight = 0;
        halfOpenSuccesses = 0;
    }
}
