package com.travelplatform.service.email;

/** What the registration email needs. Filled by the auth module from its user. */
public record RegistrationEmailData(Long userId, String recipientEmail, String firstName) {
}
