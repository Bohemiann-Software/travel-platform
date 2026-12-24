package com.travelplatform.service;

import com.travelplatform.dto.response.FlightOfferResponse;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ShownPricesTest {

    private static final Instant NOW = Instant.parse("2026-12-24T12:00:00Z");

    private Instant now = NOW;

    private final ShownPrices shown = new ShownPrices(new Clock() {
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        public Instant instant() {
            return now;
        }
    });

    private static FlightOfferResponse offer(String amount, Instant expiresAt) {
        FlightOfferResponse offer = mock(FlightOfferResponse.class);
        when(offer.offerId()).thenReturn("off_1");
        when(offer.passengerCount()).thenReturn(1);
        when(offer.totalAmount()).thenReturn(new BigDecimal(amount));
        when(offer.currency()).thenReturn("EUR");
        when(offer.expiresAt()).thenReturn(expiresAt);
        return offer;
    }

    @Test
    void everyPriceAnOfferWasShownAtIsRemembered() {
        FlightOfferResponse first = offer("219.50", null);
        FlightOfferResponse second = offer("219.14", null);
        shown.flight(first);
        shown.flight(second);

        assertThat(shown.flight("off_1", 1, new BigDecimal("219.5"), "eur")).containsSame(first);
        assertThat(shown.flight("off_1", 1, new BigDecimal("219.14"), "EUR")).containsSame(second);
    }

    @Test
    void aPriceThatWasNeverShownIsNotFound() {
        shown.flight(offer("219.50", null));

        assertThat(shown.flight("off_1", 1, new BigDecimal("1.00"), "EUR")).isEmpty();
        assertThat(shown.flight("off_1", 2, new BigDecimal("219.50"), "EUR")).isEmpty();
    }

    @Test
    void aShownPriceIsForgottenAfterHalfAnHour() {
        shown.flight(offer("219.50", null));
        now = NOW.plus(Duration.ofMinutes(31));

        assertThat(shown.flight("off_1", 1, new BigDecimal("219.50"), "EUR")).isEmpty();
    }

    @Test
    void anOfferWhoseFareRanOutIsNotReused() {
        shown.flight(offer("219.50", NOW.plusSeconds(60)));
        now = NOW.plusSeconds(120);

        assertThat(shown.flight("off_1", 1, new BigDecimal("219.50"), "EUR")).isEmpty();
    }
}
