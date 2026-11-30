package com.travelplatform.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Email settings read from {@code app.mail.from} and {@code app.frontend-base-url} in application.yml.
 * The SMTP server itself is configured under {@code spring.mail.*}.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app")
public class EmailProperties {

    private final Mail mail = new Mail();

    /** Base address of the React frontend; the password reset link points to {@code <base>/reset-password}. */
    private String frontendBaseUrl = "http://localhost:5173";

    @Getter
    @Setter
    public static class Mail {
        /** Sender address of every email. */
        private String from = "no-reply@travelplatform.local";
    }
}
