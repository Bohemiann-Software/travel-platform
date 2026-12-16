package com.travelplatform.entity;

import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;

/** A single recipient mailbox, stored exactly as supplied, without a display name. */
public record EmailAddress(String value) {

    public EmailAddress {
        if (value == null || value.isBlank() || value.codePointCount(0, value.length()) > 255
                || value.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Expected a single email address of up to 255 characters");
        }
        try {
            InternetAddress parsed = new InternetAddress(value, true);
            if (parsed.isGroup() || !value.equals(parsed.getAddress())) {
                throw new IllegalArgumentException("Expected a bare recipient email address");
            }
        } catch (AddressException ex) {
            throw new IllegalArgumentException("Invalid recipient email address");
        }
    }
}
