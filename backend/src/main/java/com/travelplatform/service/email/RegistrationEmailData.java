package com.travelplatform.service.email;

import com.travelplatform.entity.EmailAddress;

/** What the registration email needs. Filled by the auth module from its user. */
public record RegistrationEmailData(Long userId, EmailAddress recipientEmail, String firstName) {
}
