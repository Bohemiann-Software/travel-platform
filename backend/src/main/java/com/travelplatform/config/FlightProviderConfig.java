package com.travelplatform.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.service.gateway.DuffelFlightProvider;
import com.travelplatform.service.gateway.FlightProvider;
import com.travelplatform.service.gateway.MockFlightProvider;
import com.travelplatform.service.gateway.ProviderRateLimiter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * Configures the flight provider beans, the same way {@link HotelProviderConfig}
 * does for hotels: the mock is always registered, and when
 * {@code app.flights.provider=duffel} and {@code DUFFEL_ACCESS_TOKEN} is set the
 * Duffel provider is registered as well and marked {@link Primary}.
 */
@Slf4j
@Configuration
public class FlightProviderConfig {

    @Bean
    public MockFlightProvider mockFlightProvider(ObjectMapper objectMapper, FlightProperties properties) {
        if (!"duffel".equalsIgnoreCase(properties.getProvider())) {
            log.info("Flight provider: sample data");
        } else if (!properties.isDuffelConfigured()) {
            log.warn("app.flights.provider=duffel but no DUFFEL_ACCESS_TOKEN is set; using the sample data");
        }
        return new MockFlightProvider(objectMapper);
    }

    @Bean
    @Primary
    @Conditional(DuffelEnabledCondition.class)
    public FlightProvider duffelFlightProvider(RestClient.Builder restClientBuilder,
                                               FlightProperties properties,
                                               ObjectMapper objectMapper) {
        log.info("Flight provider: Duffel at {}", properties.getBaseUrl());
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(properties.getTimeoutMillis()));
        requestFactory.setReadTimeout(Duration.ofMillis(properties.getTimeoutMillis()));
        RestClient restClient = restClientBuilder.clone()
                .baseUrl(properties.getBaseUrl())
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getAccessToken())
                .defaultHeader("Duffel-Version", properties.getApiVersion())
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
        ProviderRateLimiter rateLimiter =
                new ProviderRateLimiter(properties.getMaxRequestsPerMinute(), Duration.ofMinutes(1));
        return new DuffelFlightProvider(restClient, properties.getCurrency(), objectMapper, rateLimiter);
    }

    static class DuffelEnabledCondition implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            FlightProperties properties = Binder.get(context.getEnvironment())
                    .bind("app.flights", FlightProperties.class)
                    .orElseGet(FlightProperties::new);
            return "duffel".equalsIgnoreCase(properties.getProvider()) && properties.isDuffelConfigured();
        }
    }
}
