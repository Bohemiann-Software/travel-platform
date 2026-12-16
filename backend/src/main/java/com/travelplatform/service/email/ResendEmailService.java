package com.travelplatform.service.email;

import com.travelplatform.config.EmailProperties;
import com.travelplatform.entity.EmailAddress;
import com.travelplatform.repository.EmailNotificationRepository;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * Sends emails synchronously via Resend's HTTPS REST API ({@code POST /emails}) so production
 * deployments on Render Free work over port 443 even when outbound SMTP ports are blocked.
 */
public class ResendEmailService extends AbstractEmailService {

    private static final String USER_AGENT = "travel-platform-backend/1.0";

    private final RestClient restClient;
    private final String apiKey;

    public ResendEmailService(RestClient restClient, EmailNotificationRepository notificationRepository,
                              PlatformTransactionManager transactionManager, EmailProperties properties) {
        super(notificationRepository, transactionManager, properties);
        this.restClient = restClient;
        this.apiKey = properties.getMail().getResendApiKey();
    }

    @Override
    protected void deliver(EmailAddress recipient, EmailContent email) {
        restClient.post()
                .uri("/emails")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .header(HttpHeaders.USER_AGENT, USER_AGENT)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "from", properties.getMail().getFrom(),
                        "to", List.of(recipient.value()),
                        "subject", email.subject(),
                        "text", email.body()))
                .retrieve()
                .toBodilessEntity();
    }
}

