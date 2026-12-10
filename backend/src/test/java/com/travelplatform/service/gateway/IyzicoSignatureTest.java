package com.travelplatform.service.gateway;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IyzicoSignatureTest {

    private static final String API_KEY = "sandbox-key";
    private static final String SECRET = "sandbox-secret";

    @Test
    @DisplayName("Authorization header is IYZWSv2 + base64(apiKey:..&randomKey:..&signature:..)")
    void authorizationHeader() {
        String body = "{\"locale\":\"tr\",\"conversationId\":\"PRN-2HT6\"}";

        String header = IyzicoSignature.authorizationHeader(
                API_KEY, SECRET, "123456789",
                "/payment/iyzipos/checkoutform/initialize/auth/ecom", body);

        assertThat(header).isEqualTo("IYZWSv2 YXBpS2V5OnNhbmRib3gta2V5JnJhbmRvbUtleToxMjM0NTY3ODkmc2lnbmF0dXJlOjUxMTQ0YjZhOWRl"
                + "NDZhNjQ5ZjNlMzA3YTk2MDNkNTQ4YmZlNGRjMzAxZTM4MzE4OWI5ZjFjZTgxOWNmYzM0Mjc=");
    }

    @Test
    @DisplayName("Webhook V3 signature = HMAC(secret + eventType + paymentId + token + conversationId + status)")
    void webhookSignature() {
        String sig = IyzicoSignature.webhookSignature(
                SECRET, "CHECKOUT_FORM_AUTH", "98765", "tok123", "PRN-2HT6", "SUCCESS");

        assertThat(sig).isEqualTo("42f4456f4c2d5bb21200e25fb4462ed76fbf2bc6b08c1545ce2737c7b285ca3a");
    }

    @Test
    @DisplayName("Initialize response signature = HMAC(conversationId:token)")
    void initializeResponseSignature() {
        assertThat(IyzicoSignature.initializeResponseSignature(SECRET, "PRN-2HT6", "tok123"))
                .isEqualTo("8559680b5725e0be48c2e5f375af690474fa6330ea7ed363f47aa8df7f59cbaa");
    }

    @Test
    @DisplayName("Retrieve response signature strips trailing zeros from prices (10.50 -> 10.5)")
    void retrieveResponseSignature() {
        String sig = IyzicoSignature.retrieveResponseSignature(
                SECRET, "SUCCESS", "98765", "TRY", "BSK1", "PRN-2HT6", "10.50", "10.50", "tok123");

        assertThat(sig).isEqualTo("f40be5e7540c9d3a6b9faa988a421bb1fc1e5b4f811ceff2b60e4c4e08931fac");
    }

    @Test
    @DisplayName("matches compares signatures case-insensitively and rejects null/different values")
    void matches() {
        assertThat(IyzicoSignature.matches("ABCDEF", "abcdef")).isTrue();
        assertThat(IyzicoSignature.matches("abcdef", "abcdeg")).isFalse();
        assertThat(IyzicoSignature.matches(null, "abcdef")).isFalse();
        assertThat(IyzicoSignature.matches("abcdef", null)).isFalse();
    }

    @Test
    @DisplayName("normalizePrice drops trailing zeros and a dangling dot")
    void normalizePrice() {
        assertThat(IyzicoSignature.normalizePrice("10.50")).isEqualTo("10.5");
        assertThat(IyzicoSignature.normalizePrice("10.00")).isEqualTo("10");
        assertThat(IyzicoSignature.normalizePrice("0.30")).isEqualTo("0.3");
        assertThat(IyzicoSignature.normalizePrice("100")).isEqualTo("100");
    }
}
