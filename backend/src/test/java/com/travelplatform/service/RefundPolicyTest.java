package com.travelplatform.service;

import com.travelplatform.config.BookingProperties;
import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * "Today" is 20 December in Istanbul (the clock is 09:00 UTC, noon there). Hotels follow the cancellation
 * terms of the room that was booked, flights those of the fare, everything else may be cancelled up to one
 * day before it starts.
 */
class RefundPolicyTest {

    private static final Instant NOW = Instant.parse("2026-12-20T09:00:00Z");
    private static final BigDecimal PAID = new BigDecimal("1500.00");
    private static final LocalDate FAR = LocalDate.of(2026, 12, 30);

    private final RefundPolicy policy = new RefundPolicy(Clock.fixed(NOW, ZoneOffset.UTC), new BookingProperties());

    private static Booking.BookingBuilder booking(BookingItemType type, LocalDate start) {
        return Booking.builder()
                .itemType(type)
                .status(BookingStatus.CONFIRMED)
                .serviceStartDate(start)
                .serviceEndDate(start.plusDays(2));
    }

    private static Map<String, Object> room(boolean refundable, String freeCancellationUntil) {
        Map<String, Object> snapshot = new HashMap<>();
        snapshot.put("refundable", refundable);
        snapshot.put("freeCancellationUntil", freeCancellationUntil);
        return snapshot;
    }

    private boolean cancellable(Booking.BookingBuilder booking) {
        return policy.assess(booking.build(), PAID).cancellable();
    }

    // ---- packages and everything without terms: one day before it starts ----

    @Test
    @DisplayName("a package may be cancelled when it starts more than a day away, and is refunded in full")
    void package_startsInTwoDays_isRefundedInFull() {
        RefundDecision decision = policy.assess(booking(BookingItemType.PACKAGE, LocalDate.of(2026, 12, 22)).build(), PAID);

        assertThat(decision.cancellable()).isTrue();
        assertThat(decision.refundAmount()).isEqualByComparingTo("1500.00");
    }

    @Test
    @DisplayName("a package that starts tomorrow may still be cancelled today")
    void package_startsTomorrow_isCancellable() {
        assertThat(cancellable(booking(BookingItemType.PACKAGE, LocalDate.of(2026, 12, 21)))).isTrue();
    }

    @Test
    @DisplayName("a package that starts today or already started cannot be cancelled and refunds nothing")
    void package_startsToday_isNotCancellable() {
        RefundDecision decision = policy.assess(booking(BookingItemType.PACKAGE, LocalDate.of(2026, 12, 20)).build(), PAID);

        assertThat(decision.cancellable()).isFalse();
        assertThat(decision.refundAmount()).isEqualByComparingTo("0");
        assertThat(cancellable(booking(BookingItemType.PACKAGE, LocalDate.of(2026, 12, 18)))).isFalse();
    }

    // ---- hotels: the terms of the room ----

    @Test
    @DisplayName("a refundable hotel room may be cancelled until its free cancellation deadline, with a full refund")
    void hotel_beforeDeadline_isRefundedInFull() {
        RefundDecision decision = policy.assess(booking(BookingItemType.HOTEL, FAR)
                .snapshotDetails(room(true, "2026-12-20T10:00:00Z")).build(), PAID);

        assertThat(decision.cancellable()).isTrue();
        assertThat(decision.refundAmount()).isEqualByComparingTo("1500.00");
    }

    @Test
    @DisplayName("the deadline itself still counts as in time")
    void hotel_exactlyAtDeadline_isCancellable() {
        assertThat(cancellable(booking(BookingItemType.HOTEL, FAR)
                .snapshotDetails(room(true, "2026-12-20T09:00:00Z")))).isTrue();
    }

    @Test
    @DisplayName("after the free cancellation deadline the hotel cannot be cancelled, even far before check-in")
    void hotel_afterDeadline_isNotCancellable() {
        assertThat(cancellable(booking(BookingItemType.HOTEL, LocalDate.of(2027, 1, 30))
                .snapshotDetails(room(true, "2026-12-20T08:59:59Z")))).isFalse();
    }

    @Test
    @DisplayName("a non-refundable room cannot be cancelled")
    void hotel_nonRefundable_isNotCancellable() {
        assertThat(cancellable(booking(BookingItemType.HOTEL, LocalDate.of(2027, 1, 30))
                .snapshotDetails(room(false, null)))).isFalse();
    }

    @Test
    @DisplayName("a refundable room without a usable deadline falls back to the one-day rule")
    void hotel_refundableWithoutDeadline_usesTheOneDayRule() {
        assertThat(cancellable(booking(BookingItemType.HOTEL, FAR).snapshotDetails(room(true, null)))).isTrue();
        assertThat(cancellable(booking(BookingItemType.HOTEL, FAR).snapshotDetails(room(true, "not a date")))).isTrue();
        assertThat(cancellable(booking(BookingItemType.HOTEL, LocalDate.of(2026, 12, 20))
                .snapshotDetails(room(true, null)))).isFalse();
    }

    @Test
    @DisplayName("a hotel booking without terms in its snapshot falls back to the one-day rule")
    void hotel_withoutSnapshot_usesTheOneDayRule() {
        assertThat(cancellable(booking(BookingItemType.HOTEL, FAR))).isTrue();
        assertThat(cancellable(booking(BookingItemType.HOTEL, LocalDate.of(2026, 12, 20)).snapshotDetails(Map.of())))
                .isFalse();
    }

    // ---- flights: the terms of the fare, stored on the booking by the server ----

    @Test
    @DisplayName("a fare that does not allow refunds cannot be cancelled, however far the flight is")
    void flight_refundNotAllowed_isNotCancellable() {
        assertThat(cancellable(booking(BookingItemType.FLIGHT, LocalDate.of(2027, 2, 1)).fareConditions(fare(false, null)))).isFalse();
    }

    @Test
    @DisplayName("a fare that allows refunds without a penalty is refunded in full")
    void flight_refundAllowedNoPenalty_isRefundedInFull() {
        RefundDecision free = policy.assess(booking(BookingItemType.FLIGHT, FAR).fareConditions(fare(true, BigDecimal.ZERO)).build(), PAID);
        RefundDecision unspecified = policy.assess(booking(BookingItemType.FLIGHT, FAR).fareConditions(fare(true, null)).build(), PAID);

        assertThat(free.cancellable()).isTrue();
        assertThat(free.refundAmount()).isEqualByComparingTo("1500.00");
        assertThat(unspecified.refundAmount()).isEqualByComparingTo("1500.00");
    }

    @Test
    @DisplayName("a fare penalty is kept: the refund is the payment minus the penalty")
    void flight_penalty_isDeducted() {
        RefundDecision decision = policy.assess(booking(BookingItemType.FLIGHT, FAR).fareConditions(fare(true, new BigDecimal("200.00"))).build(), PAID);

        assertThat(decision.cancellable()).isTrue();
        assertThat(decision.refundAmount()).isEqualByComparingTo("1300.00");
    }

    @Test
    @DisplayName("a penalty as large as the payment, or larger, can be cancelled but refunds nothing")
    void flight_penaltyAtLeastThePayment_refundsNothing() {
        RefundDecision equal = policy.assess(booking(BookingItemType.FLIGHT, FAR).fareConditions(fare(true, new BigDecimal("1500.00"))).build(), PAID);
        RefundDecision larger = policy.assess(booking(BookingItemType.FLIGHT, FAR).fareConditions(fare(true, new BigDecimal("2000.00"))).build(), PAID);

        assertThat(equal.cancellable()).isTrue();
        assertThat(equal.refundAmount()).isEqualByComparingTo("0");
        assertThat(larger.cancellable()).isTrue();
        assertThat(larger.refundAmount()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("a flight whose fare rules are unknown follows the one-day rule")
    void flight_unknownRules_useTheOneDayRule() {
        assertThat(cancellable(booking(BookingItemType.FLIGHT, LocalDate.of(2026, 12, 21)))).isTrue();
        assertThat(cancellable(booking(BookingItemType.FLIGHT, LocalDate.of(2026, 12, 20)))).isFalse();
    }

    @Test
    @DisplayName("an allowed fare is still cancelled up to one day before the flight, not on the day")
    void flight_refundAllowed_stillNeedsOneDay() {
        assertThat(cancellable(booking(BookingItemType.FLIGHT, LocalDate.of(2026, 12, 21)).fareConditions(fare(true, null)))).isTrue();
        assertThat(cancellable(booking(BookingItemType.FLIGHT, LocalDate.of(2026, 12, 20)).fareConditions(fare(true, null)))).isFalse();
    }

    @Test
    @DisplayName("a penalty read back from JSON is deducted whatever number type it arrives as")
    void flight_penaltyReadBackFromJson_isDeducted() {
        for (Number penalty : List.of(200, 200.0, new BigDecimal("200.00"))) {
            RefundDecision decision = policy.assess(booking(BookingItemType.FLIGHT, FAR)
                    .fareConditions(fare(true, penalty)).build(), PAID);

            assertThat(decision.refundAmount()).isEqualByComparingTo("1300.00");
        }
    }

    /** The fare conditions as they are kept on the booking. */
    private static Map<String, Object> fare(Boolean refundAllowed, Number refundPenalty) {
        Map<String, Object> map = new HashMap<>();
        map.put("refundAllowed", refundAllowed);
        map.put("refundPenalty", refundPenalty);
        return map;
    }
}
