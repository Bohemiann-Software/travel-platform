package com.travelplatform.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.service.gateway.IyzicoPaymentGateway;
import com.travelplatform.service.gateway.MockPaymentGateway;
import com.travelplatform.service.gateway.PaymentGateway;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/** Registers the payment gateway chosen by {@code payment.provider}. The mock is the default. */
@Slf4j
@Configuration
public class PaymentGatewayConfig {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(15);

    @Bean
    @ConditionalOnProperty(prefix = "payment", name = "provider", havingValue = "mock", matchIfMissing = true)
    public PaymentGateway mockPaymentGateway(PaymentProperties properties) {
        log.info("Payment gateway: mock, no money moves");
        return new MockPaymentGateway(properties.getMockPageUrl());
    }

    /**
     * Unlike the hotel provider, a missing key does not fall back to the mock: the mock reports every
     * checkout as paid, so bookings would be confirmed without any payment.
     */
    @Bean
    @ConditionalOnProperty(prefix = "payment", name = "provider", havingValue = "iyzico")
    public PaymentGateway iyzicoPaymentGateway(RestClient.Builder restClientBuilder, PaymentProperties properties,
                                               ObjectMapper objectMapper) {
        PaymentProperties.Iyzico iyzico = properties.getIyzico();
        if (iyzico.getApiKey().isBlank() || iyzico.getSecretKey().isBlank()) {
            throw new IllegalStateException(
                    "payment.provider=iyzico needs IYZICO_API_KEY and IYZICO_SECRET_KEY to be set");
        }
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
        requestFactory.setReadTimeout(READ_TIMEOUT);
        log.info("Payment gateway: iyzico at {}", iyzico.getBaseUrl());
        RestClient restClient = restClientBuilder.clone()
                .baseUrl(iyzico.getBaseUrl())
                .requestFactory(requestFactory)
                .build();
        return new IyzicoPaymentGateway(restClient, properties, objectMapper);
    }
}
