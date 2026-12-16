package com.travelplatform.service.email;

import com.travelplatform.config.EmailProperties;
import com.travelplatform.entity.EmailAddress;
import com.travelplatform.entity.EmailNotification;
import com.travelplatform.entity.EmailStatus;
import com.travelplatform.entity.EmailType;
import com.travelplatform.repository.EmailNotificationRepository;
import lombok.extern.slf4j.Slf4j;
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
 * Shared transaction-deferral, reset-link formatting, secret redaction, and {@code email_notifications}
 * audit logging for all {@link EmailService} transports (ER v1.3 decision 21).
 */
@Slf4j
abstract class AbstractEmailService implements EmailService {

    static final int MAX_ERROR_LENGTH = 1000;
    private static final String REDACTED = "[redacted]";

    protected final EmailProperties properties;
    private final EmailNotificationRepository notificationRepository;
    private final TransactionTemplate newTransaction;

    protected AbstractEmailService(EmailNotificationRepository notificationRepository,
                                   PlatformTransactionManager transactionManager,
                                   EmailProperties properties) {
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

    /** Sends one rendered email over the concrete transport; throws a RuntimeException on failure. */
    protected abstract void deliver(EmailAddress recipient, EmailContent email);

    private String resetLink(String rawToken) {
        String base = properties.getFrontendBaseUrl();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/reset-password?token=" + URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
    }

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
            deliver(recipient, content.get());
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
