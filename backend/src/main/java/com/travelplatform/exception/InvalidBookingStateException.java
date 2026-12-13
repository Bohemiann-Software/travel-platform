package com.travelplatform.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** Thrown when a booking cannot move to the requested status (HTTP 409). */
@ResponseStatus(HttpStatus.CONFLICT)
public class InvalidBookingStateException extends RuntimeException {

    public InvalidBookingStateException(String message) {
        super(message);
    }
}
