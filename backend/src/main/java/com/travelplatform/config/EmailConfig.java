package com.travelplatform.config;

import com.travelplatform.repository.EmailNotificationRepository;
import com.travelplatform.service.email.EmailService;
import com.travelplatform.service.email.ResendEmailService;
import com.travelplatform.service.email.SmtpEmailService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * Selects the active {@link EmailService} transport: Resend HTTPS API when {@code RESEND_API_KEY}
 * is configured, or SMTP ({@link SmtpEmailService}) for local Mailpit and integration tests.
 */
@Configuration
public class EmailConfig {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    @Bean
    public EmailService emailService(JavaMailSender mailSender,
                                     EmailNotificationRepository notificationRepository,
                                     PlatformTransactionManager transactionManager,
                                     EmailProperties properties,
                                     RestClient.Builder restClientBuilder) {
        if (StringUtils.hasText(properties.getMail().getResendApiKey())) {
            SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
            requestFactory.setConnectTimeout(TIMEOUT);
            requestFactory.setReadTimeout(TIMEOUT);
            RestClient restClient = restClientBuilder
                    .baseUrl(properties.getMail().getResendBaseUrl())
                    .requestFactory(requestFactory)
                    .build();
            return new ResendEmailService(restClient, notificationRepository, transactionManager, properties);
        }
        return new SmtpEmailService(mailSender, notificationRepository, transactionManager, properties);
    }
}

