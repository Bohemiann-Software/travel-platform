package com.travelplatform.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Settings of the hotels module ({@code app.hotels.*}).
 *
 * Every value has a default, so the module runs out of the box on seeded data;
 * the API key is read from the environment only and is never committed
 * (travel API research v1.0, section 5).
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.hotels")
public class HotelProperties {

    /** Which provider to use: {@code liteapi} or {@code mock}. */
    private String provider = "mock";

    private String baseUrl = "https://api.liteapi.travel/v3.0";

    /** LiteAPI sandbox or production key; empty means the provider cannot be used. */
    private String apiKey = "";

    /** Nationality sent with a rates search; the provider requires one. */
    private String guestNationality = "TR";

    /** Room offers per hotel in a search; one is enough for a result list. */
    private int maxRatesPerHotel = 1;

    /** Room offers per hotel on the detail page. */
    private int maxRatesPerHotelDetail = 10;

    /** Attempts per provider call, including the first one (sandbox limit is 5 per second). */
    private int maxAttempts = 3;

    /** Backoff before a retry; multiplied by the attempt number. */
    private long retryBackoffMillis = 250;

    private long connectTimeoutMillis = 3000;

    private long readTimeoutMillis = 8000;

    /** How long an identical search is served from memory. */
    private long cacheTtlMinutes = 5;

    /** Currency requested from the provider when the caller does not name one. */
    private String defaultCurrency = "EUR";

    /** Largest page the search endpoint will return. */
    private int maxPageSize = 50;

    /** Hotels per amenity lookup call; the provider takes a list of hotel ids. */
    private int facilityBatchSize = 50;

    /** Photographs kept from the provider gallery; it returns dozens per hotel. */
    private int maxImages = 24;

    /** Nearby landmarks kept, nearest first. */
    private int maxLandmarks = 6;

    public boolean isLiteApiConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }
}
