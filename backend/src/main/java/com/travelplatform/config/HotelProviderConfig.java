package com.travelplatform.config;

import com.travelplatform.service.gateway.HotelProvider;
import com.travelplatform.service.gateway.LiteApiHotelProvider;
import com.travelplatform.service.gateway.MockHotelProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.client.RestClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * Chooses the hotel provider that runs.
 *
 * {@code app.hotels.provider=liteapi} uses the sandbox, anything else (and the
 * default) uses the seeded mock. If LiteAPI is asked for but no API key is
 * configured, the mock is used and a warning is logged rather than letting the
 * application start with a provider that cannot answer.
 *
 * The mock bean always exists, because the service uses it as the fallback when
 * the real provider fails (FR-13).
 */
@Slf4j
@Configuration
public class HotelProviderConfig {

    @Bean
    @Primary
    public HotelProvider hotelProvider(HotelProperties properties, MockHotelProvider mockHotelProvider) {
        if (!"liteapi".equalsIgnoreCase(properties.getProvider())) {
            log.info("Hotel provider: seeded mock data");
            return mockHotelProvider;
        }
        if (!properties.isLiteApiConfigured()) {
            log.warn("app.hotels.provider=liteapi but no LITEAPI_KEY is set; falling back to the seeded mock");
            return mockHotelProvider;
        }
        log.info("Hotel provider: LiteAPI at {}", properties.getBaseUrl());
        return new LiteApiHotelProvider(liteApiRestClient(properties), properties);
    }

    private RestClient liteApiRestClient(HotelProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(properties.getConnectTimeoutMillis()));
        requestFactory.setReadTimeout(Duration.ofMillis(properties.getReadTimeoutMillis()));

        return RestClient.builder()
                .baseUrl(properties.getBaseUrl())
                .requestFactory(requestFactory)
                .defaultHeader("X-API-Key", properties.getApiKey())
                .defaultHeader("Accept", "application/json")
                .build();
    }

    /** Keeps the timeouts of any other RestClient in the application sane. */
    @Bean
    public RestClientCustomizer defaultRestClientTimeouts() {
        return builder -> {
            SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
            requestFactory.setConnectTimeout(Duration.ofSeconds(3));
            requestFactory.setReadTimeout(Duration.ofSeconds(10));
            builder.requestFactory(requestFactory);
        };
    }
}
