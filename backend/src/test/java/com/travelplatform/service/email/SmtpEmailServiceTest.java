package com.travelplatform.service.email;

import com.travelplatform.config.EmailProperties;
import com.travelplatform.entity.EmailAddress;
import com.travelplatform.entity.EmailNotification;
import com.travelplatform.entity.EmailStatus;
import com.travelplatform.entity.EmailType;
import com.travelplatform.repository.EmailNotificationRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class SmtpEmailServiceTest {

    private static final EmailAddress RECIPIENT = new EmailAddress("ada@example.com");
    private static final String TOKEN = "raw-Tok3n+/=secret";

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private EmailNotificationRepository notificationRepository;

    @Mock
    private PlatformTransactionManager transactionManager;

    private SmtpEmailService emailService;

    private final RegistrationEmailData registration =
            new RegistrationEmailData(7L, RECIPIENT, "Ada");

    private final BookingEmailData booking = new BookingEmailData(
            42L, "BK-20261120-ABCD", 7L, RECIPIENT, "Ada", "Hotel Roma, Rome",
            LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 5), 2, new BigDecimal("1250.00"), "TRY");

    @BeforeEach
    void setUp() {
        EmailProperties properties = new EmailProperties();
        properties.getMail().setFrom("no-reply@travel.example");
        properties.setFrontendBaseUrl("https://travel.example/"); // trailing slash on purpose
        emailService = new SmtpEmailService(mailSender, notificationRepository, transactionManager, properties);
    }

    @AfterEach
    void clearTransactionSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private SimpleMailMessage sentMessage() {
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        return captor.getValue();
    }

    private EmailNotification savedNotification() {
        ArgumentCaptor<EmailNotification> captor = ArgumentCaptor.forClass(EmailNotification.class);
        verify(notificationRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("registration: a welcome email (no verification link) is sent and logged as SENT")
    void registration() {
        emailService.sendRegistration(registration);

        SimpleMailMessage message = sentMessage();
        assertThat(message.getTo()).containsExactly("ada@example.com");
        assertThat(message.getFrom()).isEqualTo("no-reply@travel.example");
        assertThat(message.getSubject()).contains("Welcome");
        assertThat(message.getText()).contains("Hello Ada").doesNotContain("verify").doesNotContain("http");

        EmailNotification notification = savedNotification();
        assertThat(notification.getType()).isEqualTo(EmailType.REGISTRATION);
        assertThat(notification.getStatus()).isEqualTo(EmailStatus.SENT);
        assertThat(notification.getUserId()).isEqualTo(7L);
        assertThat(notification.getBookingId()).isNull();
        assertThat(notification.getRecipientEmail()).isEqualTo(RECIPIENT);
        assertThat(notification.getSentAt()).isNotNull();
        assertThat(notification.getErrorMessage()).isNull();
    }

    @Test
    @DisplayName("password reset: the raw token appears only inside the reset link")
    void passwordResetTokenOnlyInLink() {
        emailService.sendPasswordReset(new PasswordResetEmailData(7L, RECIPIENT, "Ada",
                Instant.parse("2026-11-20T11:00:00Z")), TOKEN);

        SimpleMailMessage message = sentMessage();
        String encoded = URLEncoder.encode(TOKEN, StandardCharsets.UTF_8);
        String link = "https://travel.example/reset-password?token=" + encoded;
        assertThat(message.getText()).contains(link).contains("2026-11-20 11:00 UTC");
        String withoutLink = message.getText().replace(link, "");
        assertThat(withoutLink).doesNotContain(TOKEN).doesNotContain(encoded);
        assertThat(message.getSubject()).doesNotContain(TOKEN);

        EmailNotification notification = savedNotification();
        assertThat(notification.getType()).isEqualTo(EmailType.PASSWORD_RESET);
        assertThat(notification.getStatus()).isEqualTo(EmailStatus.SENT);
        assertThat(notification.getErrorMessage()).isNull();
    }

    @Test
    @DisplayName("password reset: a failure is logged without the token, in the table and in the log output")
    void passwordResetTokenNeverLogged(CapturedOutput output) {
        doThrow(new MailSendException("server rejected message containing " + TOKEN))
                .when(mailSender).send(any(SimpleMailMessage.class));

        emailService.sendPasswordReset(new PasswordResetEmailData(7L, RECIPIENT, "Ada", null), TOKEN);

        EmailNotification notification = savedNotification();
        assertThat(notification.getStatus()).isEqualTo(EmailStatus.FAILED);
        assertThat(notification.getErrorMessage()).doesNotContain(TOKEN).contains("[redacted]");
        assertThat(output.getAll()).doesNotContain(TOKEN);
    }

    @Test
    @DisplayName("booking confirmation: booking number, item, dates, travelers and price are in the email")
    void bookingConfirmation() {
        emailService.sendBookingConfirmation(booking);

        SimpleMailMessage message = sentMessage();
        assertThat(message.getSubject()).contains("BK-20261120-ABCD");
        assertThat(message.getText()).contains("Hotel Roma, Rome", "2026-12-01", "2026-12-05",
                "Travelers: 2", "1250.00 TRY");

        EmailNotification notification = savedNotification();
        assertThat(notification.getType()).isEqualTo(EmailType.BOOKING_CONFIRMATION);
        assertThat(notification.getBookingId()).isEqualTo(42L);
    }

    @Test
    @DisplayName("payment receipt: amount, payment reference and payment time are in the email")
    void paymentReceipt() {
        emailService.sendPaymentReceipt(new PaymentEmailData(42L, "BK-20261120-ABCD", 7L, RECIPIENT,
                "Ada", "Hotel Roma, Rome", new BigDecimal("1250.00"), "TRY",
                Instant.parse("2026-11-20T09:30:00Z"), "PAY-123456"));

        SimpleMailMessage message = sentMessage();
        assertThat(message.getSubject()).contains("Payment receipt");
        assertThat(message.getText()).contains("1250.00 TRY", "PAY-123456", "2026-11-20 09:30 UTC");
        assertThat(savedNotification().getType()).isEqualTo(EmailType.PAYMENT_RECEIPT);
    }

    @Test
    @DisplayName("cancellation: the text says whether a refund was started")
    void cancellation() {
        emailService.sendCancellation(booking, true);
        assertThat(sentMessage().getText()).contains("BK-20261120-ABCD", "refund of 1250.00 TRY has been requested");
        assertThat(savedNotification().getType()).isEqualTo(EmailType.CANCELLATION);
    }

    @Test
    @DisplayName("cancellation of an unpaid booking does not mention a refund")
    void cancellationWithoutRefund() {
        emailService.sendCancellation(booking, false);
        assertThat(sentMessage().getText()).contains("BK-20261120-ABCD").doesNotContain("refund");
    }

    @Test
    @DisplayName("refund: a successful and a failed refund get different texts")
    void refund() {
        emailService.sendRefund(new RefundEmailData(42L, "BK-20261120-ABCD", 7L, RECIPIENT, "Ada",
                new BigDecimal("1250.00"), "TRY", true));
        assertThat(sentMessage().getText()).contains("1250.00 TRY has been refunded");
        assertThat(savedNotification().getType()).isEqualTo(EmailType.REFUND);
    }

    @Test
    @DisplayName("refund failed: the user is told that the team will retry")
    void refundFailed() {
        emailService.sendRefund(new RefundEmailData(42L, "BK-20261120-ABCD", 7L, RECIPIENT, "Ada",
                new BigDecimal("1250.00"), "TRY", false));
        assertThat(sentMessage().getText()).contains("could not be completed").contains("retry");
    }

    @Test
    @DisplayName("a mail server failure does not throw and is logged as FAILED with the error")
    void mailFailureDoesNotThrow() {
        doThrow(new MailSendException("Connection refused")).when(mailSender).send(any(SimpleMailMessage.class));

        assertThatCode(() -> emailService.sendBookingConfirmation(booking)).doesNotThrowAnyException();

        EmailNotification notification = savedNotification();
        assertThat(notification.getStatus()).isEqualTo(EmailStatus.FAILED);
        assertThat(notification.getSentAt()).isNull();
        assertThat(notification.getErrorMessage()).contains("Connection refused");
    }

    @Test
    @DisplayName("a very long error message is cut to 1000 characters")
    void longErrorTruncated() {
        doThrow(new MailSendException("x".repeat(5000))).when(mailSender).send(any(SimpleMailMessage.class));
        emailService.sendRegistration(registration);
        assertThat(savedNotification().getErrorMessage()).hasSize(1000);
    }

    @Test
    @DisplayName("if the log row cannot be saved, the caller still gets no exception")
    void recordFailureDoesNotThrow() {
        when(notificationRepository.save(any(EmailNotification.class))).thenThrow(new IllegalStateException("db down"));

        assertThatCode(() -> emailService.sendRegistration(registration)).doesNotThrowAnyException();
        verify(mailSender).send(any(SimpleMailMessage.class));
    }

    @Test
    @DisplayName("the log row is saved in its own new transaction")
    void recordUsesNewTransaction() {
        emailService.sendRegistration(registration);
        verify(transactionManager).getTransaction(argThat(definition ->
                definition.getPropagationBehavior() == TransactionDefinition.PROPAGATION_REQUIRES_NEW));
    }

    @Test
    @DisplayName("inside a transaction the email is sent only after the commit")
    void sendsAfterCommit() {
        TransactionSynchronizationManager.initSynchronization();

        emailService.sendBookingConfirmation(booking);
        verify(mailSender, never()).send(any(SimpleMailMessage.class));

        List<TransactionSynchronization> synchronizations = TransactionSynchronizationManager.getSynchronizations();
        TransactionSynchronizationManager.clearSynchronization();
        synchronizations.forEach(TransactionSynchronization::afterCommit);

        verify(mailSender).send(any(SimpleMailMessage.class));
        assertThat(savedNotification().getStatus()).isEqualTo(EmailStatus.SENT);
    }

    @Test
    @DisplayName("inside a transaction that rolls back nothing is sent or logged")
    void nothingOnRollback() {
        TransactionSynchronizationManager.initSynchronization();

        emailService.sendBookingConfirmation(booking);

        List<TransactionSynchronization> synchronizations = TransactionSynchronizationManager.getSynchronizations();
        TransactionSynchronizationManager.clearSynchronization();
        synchronizations.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

        verify(mailSender, never()).send(any(SimpleMailMessage.class));
        verify(notificationRepository, never()).save(any(EmailNotification.class));
    }
}
