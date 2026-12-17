package com.travelplatform.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** Thrown when a departure does not have enough seats left for a booking (HTTP 409). */
@ResponseStatus(HttpStatus.CONFLICT)
public class SoldOutException extends RuntimeException {

    public SoldOutException(String message) {
        super(message);
    }
}
