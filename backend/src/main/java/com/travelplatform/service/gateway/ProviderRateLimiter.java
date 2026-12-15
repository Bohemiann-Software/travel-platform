package com.travelplatform.service.gateway;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Our own, provider-independent limit on how many requests per time window we
 * send to an external provider. It protects the provider quota (Duffel allows
 * roughly 30 requests per window) no matter how many users search at once.
 * Searches that are answered from our cache never reach it.
 *
 * Sliding window: at most {@code maxRequests} calls in any {@code window}. When
 * the limit is hit, {@link #acquire()} throws {@link ProviderRateLimitException}
 * carrying the time the oldest call leaves the window. A limit of 0 or less
 * disables the limiter.
 */
public class ProviderRateLimiter {

    private final int maxRequests;
    private final Duration window;
    private final Clock clock;
    private final Deque<Instant> calls = new ArrayDeque<>();

    public ProviderRateLimiter(int maxRequests, Duration window) {
        this(maxRequests, window, Clock.systemUTC());
    }

    ProviderRateLimiter(int maxRequests, Duration window, Clock clock) {
        this.maxRequests = maxRequests;
        this.window = window;
        this.clock = clock;
    }

    /** Records one outgoing call, or throws if the window is already full. */
    public synchronized void acquire() {
        if (maxRequests <= 0) {
            return;
        }
        Instant now = clock.instant();
        Instant windowStart = now.minus(window);
        while (!calls.isEmpty() && !calls.peekFirst().isAfter(windowStart)) {
            calls.pollFirst();
        }
        if (calls.size() >= maxRequests) {
            throw new ProviderRateLimitException(
                    "Flight provider request limit reached (" + maxRequests + " per " + window.toSeconds() + "s)",
                    calls.peekFirst().plus(window));
        }
        calls.addLast(now);
    }
}
