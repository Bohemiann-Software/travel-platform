package com.travelplatform.service.gateway;

import com.travelplatform.service.gateway.model.CheckoutRequest;
import com.travelplatform.service.gateway.model.CheckoutResult;
import com.travelplatform.service.gateway.model.CheckoutSession;

/**
 * The door to the payment gateway (iyzico). The payment service only talks to this interface, so tests
 * and CI run against {@link MockPaymentGateway} and never call a real sandbox. The running one is chosen
 * by {@code payment.provider=mock|iyzico}.
 *
 * The traveler pays on the gateway's hosted page: card data never reaches us.
 */
public interface PaymentGateway {

    /** Name stored in {@code payments.gateway}, for example IYZICO. */
    String name();

    /** Opens a checkout page for the request. Throws {@link PaymentGatewayException} on any failure. */
    CheckoutSession initialize(CheckoutRequest request);

    /**
     * Asks the gateway for the result of a checkout and verifies the answer. Throws
     * {@link PaymentGatewayException} when the gateway fails or its answer cannot be trusted.
     */
    CheckoutResult retrieve(String token, String conversationId);
}
