package com.travelplatform.service.email;

import com.travelplatform.config.EmailProperties;
import com.travelplatform.entity.EmailAddress;
import com.travelplatform.entity.EmailNotification;
import com.travelplatform.entity.EmailStatus;
import com.travelplatform.entity.EmailType;
import com.travelplatform.repository.EmailNotificationRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Sends emails synchronously over SMTP with {@link JavaMailSender} (Mailpit locally, the provider in production)
 * and logs each attempt in {@code email_notifications} (ER v1.3 decision 21).
 *
 * <ul>
 *   <li>Inside a transaction the email waits until the caller's transaction commits, then it is sent in the same
 *       thread. If the transaction rolls back, nothing is sent.</li>
 *   <li>The log row is saved in its own new transaction, so it is stored even though the caller's transaction is
 *       already finished.</li>
 *   <li>Nothing here throws to the caller: mail and database problems are caught and logged.</li>
 *   <li>Log lines contain only the email type and user id, never the recipient address, the content or the token.</li>
 * </ul>
 */
@Slf4j
@Service
public class SmtpEmailService implements EmailService {

    static final int MAX_ERROR_LENGTH = 1000;
    private static final String REDACTED = "[redacted]";

    private final JavaMailSender mailSender;
    private final EmailNotificationRepository notificationRepository;
    private final TransactionTemplate newTransaction;
    private final EmailProperties properties;

    public SmtpEmailService(JavaMailSender mailSender, EmailNotificationRepository notificationRepository,
                            PlatformTransactionManager transactionManager, EmailProperties properties) {
        this.mailSender = mailSender;
        this.notificationRepository = notificationRepository;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.properties = properties;
    }

    @Override
    public void sendRegistration(RegistrationEmailData data) {
        send(EmailType.REGISTRATION, data.userId(), null, data.recipientEmail(), null,
                () -> EmailTemplates.registration(data));
    }

    @Override
    public void sendPasswordReset(PasswordResetEmailData data, String rawToken) {
        send(EmailType.PASSWORD_RESET, data.userId(), null, data.recipientEmail(), rawToken,
                () -> EmailTemplates.passwordReset(data, resetLink(rawToken)));
    }

    @Override
    public void sendBookingConfirmation(BookingEmailData data) {
        send(EmailType.BOOKING_CONFIRMATION, data.userId(), data.bookingId(), data.recipientEmail(), null,
                () -> EmailTemplates.bookingConfirmation(data));
    }

    @Override
    public void sendPaymentReceipt(PaymentEmailData data) {
        send(EmailType.PAYMENT_RECEIPT, data.userId(), data.bookingId(), data.recipientEmail(), null,
                () -> EmailTemplates.paymentReceipt(data));
    }

    @Override
    public void sendCancellation(BookingEmailData data, boolean refundRequested) {
        send(EmailType.CANCELLATION, data.userId(), data.bookingId(), data.recipientEmail(), null,
                () -> EmailTemplates.cancellation(data, refundRequested));
    }

    @Override
    public void sendRefund(RefundEmailData data) {
        send(EmailType.REFUND, data.userId(), data.bookingId(), data.recipientEmail(), null,
                () -> EmailTemplates.refund(data));
    }

    private String resetLink(String rawToken) {
        String base = properties.getFrontendBaseUrl();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/reset-password?token=" + URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
    }

    /**
     * @param secret a value that must never reach the log row or the log output (the reset token), or null
     */
    private void send(EmailType type, Long userId, Long bookingId, EmailAddress recipient, String secret,
                      Supplier<EmailContent> content) {
        Objects.requireNonNull(recipient, "recipientEmail");
        Runnable delivery = () -> deliverAndRecord(type, userId, bookingId, recipient, secret, content);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    delivery.run();
                }
            });
        } else {
            delivery.run();
        }
    }

    private void deliverAndRecord(EmailType type, Long userId, Long bookingId, EmailAddress recipient, String secret,
                                  Supplier<EmailContent> content) {
        EmailStatus status;
        Instant sentAt = null;
        String error = null;
        try {
            EmailContent email = content.get();
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(properties.getMail().getFrom());
            message.setTo(recipient.value());
            message.setSubject(email.subject());
            message.setText(email.body());
            mailSender.send(message);
            status = EmailStatus.SENT;
            sentAt = Instant.now();
        } catch (RuntimeException e) {
            status = EmailStatus.FAILED;
            error = errorText(e, secret);
            log.warn("Email {} for user {} could not be sent: {}", type, userId, e.getClass().getSimpleName());
        }
        record(EmailNotification.builder()
                .userId(userId)
                .bookingId(bookingId)
                .type(type)
                .recipientEmail(recipient)
                .status(status)
                .sentAt(sentAt)
                .errorMessage(error)
                .build());
    }

    private void record(EmailNotification notification) {
        try {
            newTransaction.executeWithoutResult(s -> notificationRepository.save(notification));
        } catch (RuntimeException e) {
            log.error("Email notification {} for user {} could not be logged: {}",
                    notification.getType(), notification.getUserId(), e.getClass().getSimpleName());
        }
    }

    private static String errorText(RuntimeException e, String secret) {
        String text = e.getClass().getSimpleName() + ": " + e.getMessage();
        if (secret != null && !secret.isEmpty()) {
            text = text.replace(secret, REDACTED)
                    .replace(URLEncoder.encode(secret, StandardCharsets.UTF_8), REDACTED);
        }
        return text.length() > MAX_ERROR_LENGTH ? text.substring(0, MAX_ERROR_LENGTH) : text;
    }
}
