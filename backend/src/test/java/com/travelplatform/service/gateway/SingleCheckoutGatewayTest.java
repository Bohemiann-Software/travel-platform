package com.travelplatform.service.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.config.PaymentProperties;
import com.travelplatform.service.gateway.model.BasketItem;
import com.travelplatform.service.gateway.model.BuyerInfo;
import com.travelplatform.service.gateway.model.CheckoutRequest;
import com.travelplatform.service.gateway.model.CheckoutResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.http.MediaType.APPLICATION_JSON;

class SingleCheckoutGatewayTest {

    private static final String BASE_URL = "https://sandbox-api.example.test";

    private final PaymentProperties properties = new PaymentProperties();

    private final CheckoutRequest request = new CheckoutRequest("PRN-FLY111", "EUR",
            "https://example.test/callback", "41",
            List.of(new BasketItem("41", "Booking PRN-FLY111", new BigDecimal("760.00")),
                    new BasketItem("42", "Booking PRN-BED222", new BigDecimal("147.48"))),
            new BuyerInfo("7", "Ada", "Demo", "74300864791", "ada@example.com", "+905350000000",
                    "Demo address 1", "Istanbul", "Turkey"));

    @Test
    @DisplayName("iyzico gets one basket line per booking and their sum as the price")
    void initialize_sendsEveryItem() {
        properties.getIyzico().setApiKey("key");
        properties.getIyzico().setSecretKey("secret");
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        String signature = IyzicoSignature.initializeResponseSignature("secret", "PRN-FLY111", "tok-1");
        server.expect(requestTo(BASE_URL + "/payment/iyzipos/checkoutform/initialize/auth/ecom"))
                .andExpect(jsonPath("$.price").value("907.48"))
                .andExpect(jsonPath("$.paidPrice").value("907.48"))
                .andExpect(jsonPath("$.basketId").value("41"))
                .andExpect(jsonPath("$.basketItems.length()").value(2))
                .andExpect(jsonPath("$.basketItems[1].id").value("42"))
                .andExpect(jsonPath("$.basketItems[1].price").value("147.48"))
                .andRespond(withSuccess("{\"status\":\"success\",\"token\":\"tok-1\","
                        + "\"paymentPageUrl\":\"https://pay.example.test\",\"signature\":\"" + signature + "\"}",
                        APPLICATION_JSON));

        new IyzicoPaymentGateway(builder.build(), properties, new ObjectMapper()).initialize(request);

        server.verify();
    }

    @Test
    @DisplayName("the mock gateway answers with the sum and a transaction id for every item")
    void mock_answersForEveryItem() {
        MockPaymentGateway mock = new MockPaymentGateway("https://mock.example.test");
        String token = mock.initialize(request).token();

        CheckoutResult result = mock.retrieve(token, "PRN-FLY111");

        assertThat(result.paidPrice()).isEqualByComparingTo("907.48");
        assertThat(result.transactionIdsByItem()).containsOnlyKeys("41", "42");
    }
}
