package com.travelplatform.service.gateway;

import com.travelplatform.service.gateway.model.CheckoutRequest;
import com.travelplatform.service.gateway.model.CheckoutResult;
import com.travelplatform.service.gateway.model.CheckoutSession;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A gateway that never leaves the JVM: every checkout it opens is reported as a successful payment of
 * the requested amount. It is the default, so tests, CI and local runs need no sandbox account.
 */
public class MockPaymentGateway implements PaymentGateway {

    private final Map<String, CheckoutRequest> openCheckouts = new ConcurrentHashMap<>();

    @Override
    public String name() {
        return "MOCK";
    }

    @Override
    public CheckoutSession initialize(CheckoutRequest request) {
        String token = "mock-" + UUID.randomUUID();
        openCheckouts.put(token, request);
        return new CheckoutSession(token, "http://localhost:8080/mock-payment/" + token);
    }

    @Override
    public CheckoutResult retrieve(String token, String conversationId) {
        CheckoutRequest request = openCheckouts.get(token);
        if (request == null) {
            throw new PaymentGatewayException("Mock gateway has no checkout for this token");
        }
        return new CheckoutResult(true, "mock-payment-" + UUID.randomUUID(), request.conversationId(),
                request.price(), request.currency(), 1, "mock-item-" + UUID.randomUUID(), null, null);
    }
}
