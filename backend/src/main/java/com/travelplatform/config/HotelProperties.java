package com.travelplatform.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * Settings of the hotels module ({@code app.hotels.*}).
 *
 * Every value has a default, so the module runs out of the box on seeded data;
 * the API key is read from the environment only and is never committed
 * (travel API research v1.0, section 5).
 */
@Getter
@Setter
@Validated
@Component
@ConfigurationProperties(prefix = "app.hotels")
public class HotelProperties {

    /** Which provider to use: {@code liteapi} or {@code mock}. */
    @NotBlank
    private String provider = "mock";

    @NotBlank
    private String baseUrl = "https://api.liteapi.travel/v3.0";

    /** LiteAPI sandbox or production key; empty means the provider cannot be used. */
    private String apiKey = "";

    /** Nationality sent with a rates search; the provider requires one. */
    @NotBlank
    private String guestNationality = "TR";

    /** Room offers per hotel in a search; one is enough for a result list. */
    @Min(1)
    private int maxRatesPerHotel = 1;

    /** Room offers per hotel on the detail page. */
    @Min(1)
    private int maxRatesPerHotelDetail = 10;

    /** Attempts per provider call, including the first one (sandbox limit is 5 per second). */
    @Min(1)
    private int maxAttempts = 3;

    /** Base backoff before a retry; grows exponentially with each retry attempt. */
    @Min(0)
    private long retryBackoffMillis = 250;

    @Min(1)
    private long connectTimeoutMillis = 3000;

    @Min(1)
    private long readTimeoutMillis = 8000;

    /** How long an identical search is served from memory (0 disables caching). */
    @Min(0)
    private long cacheTtlMinutes = 5;

    /** Currency requested from the provider when the caller does not name one. */
    @NotBlank
    private String defaultCurrency = "EUR";

    /** Largest page the search endpoint will return. */
    @Min(1)
    private int maxPageSize = 50;

    /** Hotels per amenity lookup call; the provider takes a list of hotel ids. */
    @Min(1)
    private int facilityBatchSize = 50;

    /** Photographs kept from the provider gallery; it returns dozens per hotel. */
    @Min(1)
    private int maxImages = 24;

    /** Nearby landmarks kept, nearest first. */
    @Min(1)
    private int maxLandmarks = 6;

    public boolean isLiteApiConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }
}
