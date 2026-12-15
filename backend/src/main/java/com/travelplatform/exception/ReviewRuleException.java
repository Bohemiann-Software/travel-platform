package com.travelplatform.exception;

/**
 * Thrown when a review breaks one of the review rules (glossary section 4.5):
 * the booking is not completed, was already reviewed, or the user already
 * reviewed the hotel or package. Answered with HTTP 409.
 */
public class ReviewRuleException extends RuntimeException {

    public ReviewRuleException(String message) {
        super(message);
    }
}
