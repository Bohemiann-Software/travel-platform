package com.travelplatform.service.email;

/**
 * Sends the six transactional emails (FR-51 to FR-54). Other modules call this interface:
 * the auth module for {@code REGISTRATION} and {@code PASSWORD_RESET}, the booking and payment modules for the rest.
 *
 * <p>Rules every implementation keeps:
 * <ul>
 *   <li>The methods never throw because of a mail problem and never roll back the caller's transaction.
 *       A failed email is logged as {@code FAILED} in {@code email_notifications}.</li>
 *   <li>Called inside a transaction, the email is sent only after that transaction commits;
 *       if it rolls back, nothing is sent.</li>
 *   <li>Callers pass small data records, not their entities, so this module depends on no other module.</li>
 * </ul>
 */
public interface EmailService {

    /** Welcome email after registration. There is no email verification (glossary v1.1). */
    void sendRegistration(RegistrationEmailData data);

    /**
     * Password reset email with a link to the frontend reset page.
     *
     * @param rawToken the unhashed reset token; it is put only into the link and is never stored or logged
     */
    void sendPasswordReset(PasswordResetEmailData data, String rawToken);

    /** Sent when a booking becomes {@code CONFIRMED} (FR-52). */
    void sendBookingConfirmation(BookingEmailData data);

    /** Sent when a payment {@code SUCCEEDED} (FR-52). */
    void sendPaymentReceipt(PaymentEmailData data);

    /**
     * Sent when the traveler cancels a booking (FR-53).
     *
     * @param refundRequested true if the booking was paid and a refund was requested from the gateway
     */
    void sendCancellation(BookingEmailData data, boolean refundRequested);

    /** Sent when the refund result is known: {@code REFUNDED} or {@code REFUND_FAILED} (FR-53). */
    void sendRefund(RefundEmailData data);
}
