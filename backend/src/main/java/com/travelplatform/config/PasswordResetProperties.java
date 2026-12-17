package com.travelplatform.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Password reset settings read from {@code app.password-reset.*} in application.yml.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.password-reset")
public class PasswordResetProperties {

    /** Number of minutes a single-use password reset link remains valid. */
    private long expirationMinutes = 30;
}
