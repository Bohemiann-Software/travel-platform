package com.travelplatform.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.service.gateway.HotelProvider;
import com.travelplatform.service.gateway.LiteApiHotelProvider;
import com.travelplatform.service.gateway.MockHotelProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * Configures the hotel provider beans.
 *
 * {@link MockHotelProvider} is always registered once so the service layer can
 * inject it as the fallback provider (FR-13). When {@code app.hotels.provider=liteapi}
 * and {@code LITEAPI_KEY} is set, {@link LiteApiHotelProvider} is also registered
 * and marked {@link Primary}. Otherwise, {@link MockHotelProvider} is the sole
 * {@link HotelProvider} bean — avoiding duplicate bean registration and double AOP proxying.
 */
@Slf4j
@Configuration
public class HotelProviderConfig {

    @Bean
    public MockHotelProvider mockHotelProvider(ObjectMapper objectMapper, HotelProperties properties) {
        if (!"liteapi".equalsIgnoreCase(properties.getProvider())) {
            log.info("Hotel provider: seeded mock data");
        } else if (!properties.isLiteApiConfigured()) {
            log.warn("app.hotels.provider=liteapi but no LITEAPI_KEY is set; falling back to the seeded mock");
        }
        return new MockHotelProvider(objectMapper);
    }

    @Bean
    @Primary
    @Conditional(LiteApiEnabledCondition.class)
    public HotelProvider liteApiHotelProvider(
            RestClient.Builder restClientBuilder,
            HotelProperties properties,
            ObjectMapper objectMapper) {
        log.info("Hotel provider: LiteAPI at {}", properties.getBaseUrl());
        return new LiteApiHotelProvider(liteApiRestClient(restClientBuilder, properties), properties, objectMapper);
    }

    private RestClient liteApiRestClient(RestClient.Builder restClientBuilder, HotelProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(properties.getConnectTimeoutMillis()));
        requestFactory.setReadTimeout(Duration.ofMillis(properties.getReadTimeoutMillis()));

        return restClientBuilder.clone()
                .baseUrl(properties.getBaseUrl())
                .requestFactory(requestFactory)
                .defaultHeader("X-API-Key", properties.getApiKey())
                .defaultHeader("Accept", "application/json")
                .build();
    }

    static class LiteApiEnabledCondition implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            HotelProperties properties = Binder.get(context.getEnvironment())
                    .bind("app.hotels", HotelProperties.class)
                    .orElseGet(HotelProperties::new);
            return "liteapi".equalsIgnoreCase(properties.getProvider()) && properties.isLiteApiConfigured();
        }
    }
}
