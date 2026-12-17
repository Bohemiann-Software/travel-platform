package com.travelplatform.service.gateway;

/**
 * The payment gateway could not be reached, answered with an error, or sent an answer whose signature
 * does not match. The message is for the logs only, it is never shown to the traveler.
 */
public class PaymentGatewayException extends RuntimeException {

    public PaymentGatewayException(String message) {
        super(message);
    }

    public PaymentGatewayException(String message, Throwable cause) {
        super(message, cause);
    }
}
