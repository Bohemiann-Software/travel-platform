package com.travelplatform.service.gateway;

import com.travelplatform.service.gateway.model.BasketItem;
import com.travelplatform.service.gateway.model.CheckoutRequest;
import com.travelplatform.service.gateway.model.CheckoutResult;
import com.travelplatform.service.gateway.model.CheckoutSession;
import com.travelplatform.service.gateway.model.RefundRequest;
import com.travelplatform.service.gateway.model.RefundResult;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * A gateway that never leaves the JVM: every checkout it opens is reported as a successful payment of
 * the requested amount. It is the default, so tests, CI and local runs need no sandbox account.
 */
public class MockPaymentGateway implements PaymentGateway {

    private final Map<String, CheckoutRequest> openCheckouts = new ConcurrentHashMap<>();

    private final String paymentPageUrl;

    public MockPaymentGateway(String paymentPageUrl) {
        this.paymentPageUrl = paymentPageUrl;
    }

    @Override
    public String name() {
        return "MOCK";
    }

    @Override
    public CheckoutSession initialize(CheckoutRequest request) {
        String token = "mock-" + UUID.randomUUID();
        openCheckouts.put(token, request);
        // the page stands in for the gateway's, so it is told which bookings it shows (items are named by number)
        return new CheckoutSession(token,
                paymentPageUrl + "/" + token + "?bookingNumber=" + shownBookings(request));
    }

    /** One booking is named by the conversation id; several are named by their items, which carry the numbers. */
    private static String shownBookings(CheckoutRequest request) {
        return request.items().size() == 1 ? request.conversationId()
                : request.items().stream().map(BasketItem::name).collect(Collectors.joining(","));
    }

    @Override
    public CheckoutResult retrieve(String token, String conversationId) {
        CheckoutRequest request = openCheckouts.get(token);
        if (request == null) {
            throw new PaymentGatewayException("Mock gateway has no checkout for this token");
        }
        return new CheckoutResult(true, "mock-payment-" + UUID.randomUUID(), request.conversationId(),
                request.price(), request.currency(), 1,
                request.items().stream().collect(Collectors.toMap(BasketItem::id, item -> "mock-item-" + UUID.randomUUID())),
                null, null);
    }

    @Override
    public RefundResult refund(RefundRequest request) {
        return new RefundResult(true, "mock-refund-" + UUID.randomUUID(), null, null);
    }
}
