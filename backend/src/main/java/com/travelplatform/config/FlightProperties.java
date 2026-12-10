package com.travelplatform.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * Settings of the flights module ({@code app.flights.*}).
 *
 * Every value has a default, so the module runs on sample data out of the box.
 * The Duffel access token is read from the environment only and is never
 * committed (travel API research v1.0, section 5).
 */
@Getter
@Setter
@Validated
@Component
@ConfigurationProperties(prefix = "app.flights")
public class FlightProperties {

    /** Which provider to use: {@code duffel} or {@code mock}. */
    @NotBlank
    private String provider = "mock";

    @NotBlank
    private String baseUrl = "https://api.duffel.com";

    /** Duffel test-mode (or live) token; empty means the provider cannot be used. */
    private String accessToken = "";

    @NotBlank
    private String apiVersion = "v2";

    @Min(1)
    private long timeoutMillis = 10000;

    /** Platform currency: offers in any other currency are dropped, nothing is converted. */
    @NotBlank
    private String currency = "EUR";

    /** How long an identical search is served from memory (0 disables caching). */
    @Min(0)
    private long cacheTtlMinutes = 5;

    /**
     * Our own limit on requests sent to the provider per minute, whatever the provider
     * itself allows (Duffel: about 30 per window). 0 disables the limit. Searches served
     * from the cache do not count.
     */
    @Min(0)
    private int maxRequestsPerMinute = 20;

    public boolean isDuffelConfigured() {
        return accessToken != null && !accessToken.isBlank();
    }
}
