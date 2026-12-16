package com.travelplatform.service.email;

import com.travelplatform.config.EmailProperties;
import com.travelplatform.entity.EmailAddress;
import com.travelplatform.repository.EmailNotificationRepository;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Sends emails synchronously over SMTP with {@link JavaMailSender} (Mailpit locally and in tests).
 * Selected by {@link com.travelplatform.config.EmailConfig} when no {@code RESEND_API_KEY} is configured.
 */
public class SmtpEmailService extends AbstractEmailService {

    private final JavaMailSender mailSender;

    public SmtpEmailService(JavaMailSender mailSender, EmailNotificationRepository notificationRepository,
                            PlatformTransactionManager transactionManager, EmailProperties properties) {
        super(notificationRepository, transactionManager, properties);
        this.mailSender = mailSender;
    }

    @Override
    protected void deliver(EmailAddress recipient, EmailContent email) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(properties.getMail().getFrom());
        message.setTo(recipient.value());
        message.setSubject(email.subject());
        message.setText(email.body());
        mailSender.send(message);
    }
}
