package com.travelplatform.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.stream.Stream;

import static com.travelplatform.entity.PaymentStatus.FAILED;
import static com.travelplatform.entity.PaymentStatus.PENDING;
import static com.travelplatform.entity.PaymentStatus.REFUNDED;
import static com.travelplatform.entity.PaymentStatus.REFUND_FAILED;
import static com.travelplatform.entity.PaymentStatus.REFUND_PENDING;
import static com.travelplatform.entity.PaymentStatus.SUCCEEDED;
import static org.assertj.core.api.Assertions.assertThat;

/** The transitions of glossary 4.2. */
class PaymentStatusTest {

    private static final List<PaymentStatus[]> ALLOWED = List.of(
            new PaymentStatus[]{PENDING, SUCCEEDED},
            new PaymentStatus[]{PENDING, FAILED},
            new PaymentStatus[]{SUCCEEDED, REFUND_PENDING},
            new PaymentStatus[]{REFUND_PENDING, REFUNDED},
            new PaymentStatus[]{REFUND_PENDING, REFUND_FAILED},
            new PaymentStatus[]{REFUND_FAILED, REFUND_PENDING}
    );

    static Stream<Arguments> allowedPairs() {
        return ALLOWED.stream().map(p -> Arguments.of(p[0], p[1]));
    }

    static Stream<Arguments> otherPairs() {
        return Stream.of(PaymentStatus.values())
                .flatMap(from -> Stream.of(PaymentStatus.values()).map(to -> Arguments.of(from, to)))
                .filter(a -> ALLOWED.stream().noneMatch(p -> p[0] == a.get()[0] && p[1] == a.get()[1]));
    }

    @ParameterizedTest(name = "{0} -> {1} is allowed")
    @MethodSource("allowedPairs")
    @DisplayName("allowed transitions return true")
    void allowedTransitions_returnTrue(PaymentStatus from, PaymentStatus to) {
        assertThat(from.canTransitionTo(to)).isTrue();
    }

    @ParameterizedTest(name = "{0} -> {1} is rejected")
    @MethodSource("otherPairs")
    @DisplayName("all other transitions return false, including self-transitions")
    void allOtherTransitions_returnFalse(PaymentStatus from, PaymentStatus to) {
        assertThat(from.canTransitionTo(to)).isFalse();
    }

    @Test
    @DisplayName("FAILED and REFUNDED are final; REFUND_FAILED is not")
    void finalStates() {
        assertThat(FAILED.isFinal()).isTrue();
        assertThat(REFUNDED.isFinal()).isTrue();
        assertThat(REFUND_FAILED.isFinal()).isFalse();
        assertThat(PENDING.isFinal()).isFalse();
        assertThat(SUCCEEDED.isFinal()).isFalse();
        for (PaymentStatus target : PaymentStatus.values()) {
            assertThat(FAILED.canTransitionTo(target)).isFalse();
            assertThat(REFUNDED.canTransitionTo(target)).isFalse();
        }
    }
}
