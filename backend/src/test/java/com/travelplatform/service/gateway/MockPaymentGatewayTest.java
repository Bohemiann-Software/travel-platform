package com.travelplatform.service.gateway;

import java.util.List;
import com.travelplatform.service.gateway.model.BasketItem;
import com.travelplatform.service.gateway.model.BuyerInfo;
import com.travelplatform.service.gateway.model.CheckoutRequest;
import com.travelplatform.service.gateway.model.CheckoutResult;
import com.travelplatform.service.gateway.model.CheckoutSession;
import com.travelplatform.service.gateway.model.RefundRequest;
import com.travelplatform.service.gateway.model.RefundResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MockPaymentGatewayTest {

    private static final String PAGE_URL = "http://localhost:5173/mock-payment";

    private final MockPaymentGateway gateway = new MockPaymentGateway(PAGE_URL);

    private CheckoutRequest request(String conversationId, String price) {
        BuyerInfo buyer = new BuyerInfo("7", "Ada", "Lovelace", "11111111111", "ada@example.com",
                "+905350000000", "Test street 1", "Istanbul", "Turkey");
        return new CheckoutRequest(conversationId, "TRY",
                "http://localhost/callback", "BOOKING-1",
                List.of(new BasketItem("BOOKING-1", "Booking PRN-ABC234", new BigDecimal(price))), buyer);
    }

    @Test
    @DisplayName("the gateway is called MOCK")
    void name_isMock() {
        assertThat(gateway.name()).isEqualTo("MOCK");
    }

    @Test
    @DisplayName("initialize returns a token and the configured payment page URL with the token and booking number")
    void initialize_returnsTokenAndPageUrl() {
        CheckoutSession session = gateway.initialize(request("PRN-ABC234", "1500.00"));

        assertThat(session.token()).isNotBlank();
        assertThat(session.paymentPageUrl())
                .isEqualTo(PAGE_URL + "/" + session.token() + "?bookingNumber=PRN-ABC234");
    }

    @Test
    @DisplayName("each initialize returns a different token")
    void initialize_tokensDiffer() {
        CheckoutSession first = gateway.initialize(request("PRN-ABC234", "1500.00"));
        CheckoutSession second = gateway.initialize(request("PRN-ABC234", "1500.00"));

        assertThat(first.token()).isNotEqualTo(second.token());
    }

    @Test
    @DisplayName("retrieve reports a success with the amount, currency and conversation id of the request")
    void retrieve_returnsTheRememberedPayment() {
        CheckoutSession session = gateway.initialize(request("PRN-ABC234", "1500.00"));

        CheckoutResult result = gateway.retrieve(session.token(), "PRN-ABC234");

        assertThat(result.success()).isTrue();
        assertThat(result.paidPrice()).isEqualByComparingTo("1500.00");
        assertThat(result.currency()).isEqualTo("TRY");
        assertThat(result.conversationId()).isEqualTo("PRN-ABC234");
        assertThat(result.fraudStatus()).isEqualTo(1);
        assertThat(result.paymentId()).isNotBlank();
        assertThat(result.transactionIdsByItem().values()).allSatisfy(id -> assertThat(id).isNotBlank()).hasSize(1);
    }

    @Test
    @DisplayName("retrieve of a token it never issued throws PaymentGatewayException")
    void retrieve_unknownToken_throws() {
        assertThatThrownBy(() -> gateway.retrieve("unknown-token", "PRN-ABC234"))
                .isInstanceOf(PaymentGatewayException.class);
    }

    @Test
    @DisplayName("refund always succeeds and returns a refund id")
    void refund_succeeds() {
        RefundResult result = gateway.refund(new RefundRequest("PRN-ABC234", "mock-item-1", new BigDecimal("1500.00"), "TRY"));

        assertThat(result.success()).isTrue();
        assertThat(result.refundId()).isNotBlank();
        assertThat(result.errorCode()).isNull();
    }

    @Test
    @DisplayName("each refund gets a different id")
    void refund_idsDiffer() {
        RefundRequest request = new RefundRequest("PRN-ABC234", "mock-item-1", new BigDecimal("1500.00"), "TRY");

        assertThat(gateway.refund(request).refundId()).isNotEqualTo(gateway.refund(request).refundId());
    }
}
