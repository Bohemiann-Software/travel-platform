package com.travelplatform.service.gateway;

/**
 * An external provider could not answer: network failure, timeout, rate limit
 * (HTTP 429) or a server error. The hotels module catches it and answers with
 * the seeded fallback data, flagged as such (FR-11), so a provider outage never
 * turns into a stack trace for the user.
 */
public class ProviderUnavailableException extends RuntimeException {

    public ProviderUnavailableException(String message) {
        super(message);
    }

    public ProviderUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
