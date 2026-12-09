package com.travelplatform.service.email;

import com.travelplatform.entity.EmailAddress;

import java.time.Instant;

/**
 * What the password reset email needs. The raw token is deliberately not part of this record, so it cannot end up
 * in a log line through {@code toString()}; it is a separate argument of {@link EmailService#sendPasswordReset}.
 *
 * @param expiresAt when the link stops working; may be null if the auth module does not set a lifetime yet
 */
public record PasswordResetEmailData(Long userId, EmailAddress recipientEmail, String firstName, Instant expiresAt) {
}
