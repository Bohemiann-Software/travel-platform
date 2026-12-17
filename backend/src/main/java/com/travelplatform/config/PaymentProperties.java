package com.travelplatform.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Payment settings read from the {@code payment.*} keys in application.yml.
 * The iyzico keys come from the environment ({@code IYZICO_API_KEY}, {@code IYZICO_SECRET_KEY}) only and
 * are never committed or logged.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "payment")
public class PaymentProperties {

    /** Which gateway to use: {@code mock} (default) or {@code iyzico}. */
    private String provider = "mock";

    /** Public address of our callback; iyzico sends the traveler's browser here after paying. */
    private String callbackUrl = "http://localhost:8080/api/v1/payments/iyzico/callback";

    /** Frontend page the traveler is sent to after the callback was handled. */
    private String frontendReturnUrl = "http://localhost:5173/payment-result";

    /** Frontend page that stands in for the gateway's payment page when the provider is the mock. */
    private String mockPageUrl = "http://localhost:5173/mock-payment";

    private Iyzico iyzico = new Iyzico();

    private DemoBuyer demoBuyer = new DemoBuyer();

    @Getter
    @Setter
    public static class Iyzico {
        private String baseUrl = "https://sandbox-api.iyzipay.com";
        private String apiKey = "";
        private String secretKey = "";
    }

    /**
     * Fixed buyer values for the fields we do not collect yet (national ID, address, city, country, and the
     * phone when the user has none). Demo data for the sandbox only.
     */
    @Getter
    @Setter
    public static class DemoBuyer {
        private String identityNumber = "74300864791";
        private String gsmNumber = "+905350000000";
        private String address = "Demo address 1";
        private String city = "Istanbul";
        private String country = "Turkey";
    }
}
