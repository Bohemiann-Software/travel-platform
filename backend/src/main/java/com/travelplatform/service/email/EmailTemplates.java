package com.travelplatform.service.email;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * Plain-text templates, one per email type. The build has no templating library, so the texts are Java text blocks;
 * change the wording here. Times are shown in UTC, dates as ISO dates (glossary: dates without a time zone).
 */
final class EmailTemplates {

    private static final DateTimeFormatter UTC_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'").withZone(ZoneOffset.UTC);

    private static final String SIGNATURE = """

            Best regards,
            The Bohemian Software team
            """;

    private EmailTemplates() {
    }

    static EmailContent registration(RegistrationEmailData d) {
        return new EmailContent("Welcome to Bohemian Software", """
                Hello %s,

                Your Bohemian Software account is ready. You can log in with this email address and start
                searching flights, hotels and packages, plan your trips and book them.
                """.formatted(d.firstName()) + SIGNATURE);
    }

    static EmailContent passwordReset(PasswordResetEmailData d, String resetLink) {
        String validity = d.expiresAt() == null
                ? "The link can be used only once."
                : "The link can be used only once and works until " + UTC_TIME.format(d.expiresAt()) + ".";
        return new EmailContent("Reset your Bohemian Software password", """
                Hello %s,

                We received a request to reset your password. Open this link to choose a new one:

                %s

                %s
                If you did not ask for a new password, you can ignore this email; your password stays the same.
                """.formatted(d.firstName(), resetLink, validity) + SIGNATURE);
    }

    static EmailContent bookingConfirmation(BookingEmailData d) {
        return new EmailContent("Booking confirmed: " + d.bookingNumber(), """
                Hello %s,

                Your booking is confirmed.

                Booking number: %s
                Booked item: %s
                Dates: %s to %s
                Travelers: %d
                Total price: %s
                """.formatted(d.firstName(), d.bookingNumber(), d.itemTitle(), d.serviceStartDate(),
                d.serviceEndDate(), d.travelerCount(), money(d.totalAmount(), d.currency())) + SIGNATURE);
    }

    static EmailContent paymentReceipt(PaymentEmailData d) {
        return new EmailContent("Payment receipt for booking " + d.bookingNumber(), """
                Hello %s,

                We received your payment. This email is your receipt.

                Booking number: %s
                Booked item: %s
                Amount paid: %s
                Paid at: %s
                Payment reference: %s
                """.formatted(d.firstName(), d.bookingNumber(), d.itemTitle(), money(d.amount(), d.currency()),
                d.paidAt() == null ? "-" : UTC_TIME.format(d.paidAt()), d.paymentReference()) + SIGNATURE);
    }

    static EmailContent cancellation(BookingEmailData d, boolean refundRequested) {
        String refundLine = refundRequested
                ? "A refund of " + money(d.totalAmount(), d.currency())
                        + " has been requested. We will email you again when it is completed.\n"
                : "";
        return new EmailContent("Booking cancelled: " + d.bookingNumber(), """
                Hello %s,

                Your booking %s (%s) has been cancelled.
                %s""".formatted(d.firstName(), d.bookingNumber(), d.itemTitle(), refundLine) + SIGNATURE);
    }

    static EmailContent refund(RefundEmailData d) {
        String body = d.succeeded()
                ? "The amount of " + money(d.amount(), d.currency()) + " has been refunded for booking "
                        + d.bookingNumber() + ". Depending on your bank, it can take a few days to appear.\n"
                : "The refund of " + money(d.amount(), d.currency()) + " for booking " + d.bookingNumber()
                        + " could not be completed yet. Our team will retry it and email you again.\n";
        String subject = d.succeeded()
                ? "Refund completed for booking " + d.bookingNumber()
                : "Refund delayed for booking " + d.bookingNumber();
        return new EmailContent(subject, "Hello " + d.firstName() + ",\n\n" + body + SIGNATURE);
    }

    private static String money(BigDecimal amount, String currency) {
        String value = amount == null ? "-" : amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
        return currency == null ? value : value + " " + currency;
    }
}
