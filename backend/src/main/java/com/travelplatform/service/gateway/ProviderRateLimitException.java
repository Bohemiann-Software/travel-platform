package com.travelplatform.service.gateway;

import java.time.Instant;

/**
 * An external provider answered HTTP 429. It is a kind of
 * {@link ProviderUnavailableException}, so code that only wants "the provider
 * cannot answer right now" keeps working; the global handler additionally
 * turns it into 429 with a {@code Retry-After} header.
 */
public class ProviderRateLimitException extends ProviderUnavailableException {

    private final transient Instant retryAfter;

    public ProviderRateLimitException(String message, Instant retryAfter) {
        super(message);
        this.retryAfter = retryAfter;
    }

    /** When the provider window resets, or null if the provider did not say. */
    public Instant getRetryAfter() {
        return retryAfter;
    }
}
