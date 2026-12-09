package com.travelplatform.config;

import com.travelplatform.service.gateway.MockPaymentGateway;
import com.travelplatform.service.gateway.PaymentGateway;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Registers the payment gateway chosen by {@code payment.provider}. The mock is the default. */
@Configuration
public class PaymentGatewayConfig {

    @Bean
    @ConditionalOnProperty(prefix = "payment", name = "provider", havingValue = "mock", matchIfMissing = true)
    public PaymentGateway mockPaymentGateway() {
        return new MockPaymentGateway();
    }
}
