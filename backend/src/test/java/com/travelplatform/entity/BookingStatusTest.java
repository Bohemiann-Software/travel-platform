package com.travelplatform.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.stream.Stream;

import static com.travelplatform.entity.BookingStatus.CANCELLED;
import static com.travelplatform.entity.BookingStatus.COMPLETED;
import static com.travelplatform.entity.BookingStatus.CONFIRMED;
import static com.travelplatform.entity.BookingStatus.EXPIRED;
import static com.travelplatform.entity.BookingStatus.PENDING_PAYMENT;
import static org.assertj.core.api.Assertions.assertThat;

class BookingStatusTest {

    private static final List<BookingStatus[]> ALLOWED = List.of(
            new BookingStatus[]{PENDING_PAYMENT, CONFIRMED},
            new BookingStatus[]{PENDING_PAYMENT, CANCELLED},
            new BookingStatus[]{PENDING_PAYMENT, EXPIRED},
            new BookingStatus[]{CONFIRMED, COMPLETED},
            new BookingStatus[]{CONFIRMED, CANCELLED}
    );

    static Stream<Arguments> allowedPairs() {
        return ALLOWED.stream().map(p -> Arguments.of(p[0], p[1]));
    }

    static Stream<Arguments> otherPairs() {
        return Stream.of(BookingStatus.values())
                .flatMap(from -> Stream.of(BookingStatus.values()).map(to -> Arguments.of(from, to)))
                .filter(a -> ALLOWED.stream().noneMatch(p -> p[0] == a.get()[0] && p[1] == a.get()[1]));
    }

    @ParameterizedTest(name = "{0} -> {1} is allowed")
    @MethodSource("allowedPairs")
    @DisplayName("allowed transitions return true")
    void allowedTransitions_returnTrue(BookingStatus from, BookingStatus to) {
        assertThat(from.canTransitionTo(to)).isTrue();
    }

    @ParameterizedTest(name = "{0} -> {1} is rejected")
    @MethodSource("otherPairs")
    @DisplayName("all other transitions return false, including self-transitions")
    void allOtherTransitions_returnFalse(BookingStatus from, BookingStatus to) {
        assertThat(from.canTransitionTo(to)).isFalse();
    }

    @Test
    @DisplayName("CANCELLED, EXPIRED and COMPLETED are final; PENDING_PAYMENT and CONFIRMED are not")
    void finalStatesHaveNoExit() {
        for (BookingStatus status : List.of(CANCELLED, EXPIRED, COMPLETED)) {
            assertThat(status.isFinal()).isTrue();
            for (BookingStatus target : BookingStatus.values()) {
                assertThat(status.canTransitionTo(target)).isFalse();
            }
        }
        assertThat(PENDING_PAYMENT.isFinal()).isFalse();
        assertThat(CONFIRMED.isFinal()).isFalse();
    }
}
