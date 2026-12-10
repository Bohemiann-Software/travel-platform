package com.travelplatform.dto.request;

import com.travelplatform.entity.BookingItemType;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CreateBookingRequestValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private CreateBookingRequest.CreateBookingRequestBuilder validRequest() {
        return CreateBookingRequest.builder()
                .itemType(BookingItemType.FLIGHT)
                .externalOfferId("OFFER-1")
                .travelerCount(2)
                .serviceStartDate(LocalDate.of(2026, 12, 1))
                .serviceEndDate(LocalDate.of(2026, 12, 5))
                .totalAmount(new BigDecimal("1500.00"))
                .currency("TRY");
    }

    private Set<String> invalidFields(CreateBookingRequest request) {
        Set<ConstraintViolation<CreateBookingRequest>> violations = validator.validate(request);
        return violations.stream().map(v -> v.getPropertyPath().toString())
                .collect(java.util.stream.Collectors.toSet());
    }

    @Test
    @DisplayName("a valid request has no violations")
    void validRequest_hasNoViolations() {
        assertThat(validator.validate(validRequest().build())).isEmpty();
    }

    @Test
    @DisplayName("an amount with three decimals is rejected instead of silently rounded")
    void totalAmountThreeDecimals_invalid() {
        assertThat(invalidFields(validRequest().totalAmount(new BigDecimal("100.005")).build()))
                .containsExactly("totalAmount");
    }

    @Test
    @DisplayName("an amount of zero is rejected")
    void totalAmountZero_invalid() {
        assertThat(invalidFields(validRequest().totalAmount(BigDecimal.ZERO).build()))
                .containsExactly("totalAmount");
    }

    @Test
    @DisplayName("a lowercase currency code is rejected")
    void lowercaseCurrency_invalid() {
        assertThat(invalidFields(validRequest().currency("try").build())).containsExactly("currency");
    }

    @Test
    @DisplayName("a currency code that is not 3 letters is rejected")
    void currencyTwoLetters_invalid() {
        assertThat(invalidFields(validRequest().currency("TR").build())).containsExactly("currency");
    }

    @Test
    @DisplayName("a traveler count of zero is rejected")
    void travelerCountZero_invalid() {
        assertThat(invalidFields(validRequest().travelerCount(0).build())).containsExactly("travelerCount");
    }

    @Test
    @DisplayName("a long provider offer id (up to 4000 characters) is accepted")
    void externalOfferIdOfProviderLength_valid() {
        assertThat(invalidFields(validRequest().externalOfferId("X".repeat(4000)).build()))
                .isEmpty();
    }

    @Test
    @DisplayName("an external offer id over 4000 characters is rejected")
    void externalOfferIdTooLong_invalid() {
        assertThat(invalidFields(validRequest().externalOfferId("X".repeat(4001)).build()))
                .containsExactly("externalOfferId");
    }

    @Test
    @DisplayName("snapshot details with more than 50 entries are rejected")
    void snapshotDetailsTooManyEntries_invalid() {
        java.util.Map<String, Object> details = new java.util.HashMap<>();
        for (int i = 0; i < 51; i++) {
            details.put("key" + i, "value");
        }

        assertThat(invalidFields(validRequest().snapshotDetails(details).build()))
                .containsExactly("snapshotDetails");
    }

    @Test
    @DisplayName("snapshot details bigger than 10,000 characters are rejected, even with a single entry")
    void snapshotDetailsTooLarge_invalid() {
        java.util.Map<String, Object> details =
                java.util.Map.of("note", java.util.List.of("X".repeat(10_000)));

        assertThat(invalidFields(validRequest().snapshotDetails(details).build()))
                .containsExactly("snapshotDetailsSmallEnough");
    }

    @Test
    @DisplayName("a traveler count above the smallint limit is rejected instead of failing in the database")
    void travelerCount40000_invalid() {
        assertThat(invalidFields(validRequest().travelerCount(40000).build())).containsExactly("travelerCount");
    }
}
