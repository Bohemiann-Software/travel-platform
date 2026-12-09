package com.travelplatform.config;

import com.travelplatform.service.gateway.MockPaymentGateway;
import com.travelplatform.service.gateway.PaymentGateway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentGatewayConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(PaymentGatewayConfig.class, PaymentPropertiesRegistration.class);

    /** Registers PaymentProperties the way the app does (bound from payment.*). */
    @EnableConfigurationProperties(PaymentProperties.class)
    static class PaymentPropertiesRegistration {
    }

    @Test
    @DisplayName("without payment.provider the mock gateway is the only PaymentGateway")
    void default_isTheMockGateway() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(PaymentGateway.class);
            assertThat(context.getBean(PaymentGateway.class)).isInstanceOf(MockPaymentGateway.class);
        });
    }

    @Test
    @DisplayName("payment.provider=mock gives the mock gateway")
    void mock_isTheMockGateway() {
        runner.withPropertyValues("payment.provider=mock").run(context -> {
            assertThat(context).hasSingleBean(PaymentGateway.class);
            assertThat(context.getBean(PaymentGateway.class)).isInstanceOf(MockPaymentGateway.class);
        });
    }

    @Test
    @DisplayName("PaymentProperties reads payment.* settings and keeps the sandbox URL as default")
    void properties_areBound() {
        runner.withPropertyValues(
                        "payment.callback-url=https://example.test/api/v1/payments/iyzico/callback",
                        "payment.frontend-return-url=https://example.test/payment-result",
                        "payment.iyzico.api-key=sandbox-key")
                .run(context -> {
                    PaymentProperties properties = context.getBean(PaymentProperties.class);

                    assertThat(properties.getProvider()).isEqualTo("mock");
                    assertThat(properties.getCallbackUrl()).isEqualTo("https://example.test/api/v1/payments/iyzico/callback");
                    assertThat(properties.getFrontendReturnUrl()).isEqualTo("https://example.test/payment-result");
                    assertThat(properties.getIyzico().getApiKey()).isEqualTo("sandbox-key");
                    assertThat(properties.getIyzico().getBaseUrl()).isEqualTo("https://sandbox-api.iyzipay.com");
                });
    }
}
