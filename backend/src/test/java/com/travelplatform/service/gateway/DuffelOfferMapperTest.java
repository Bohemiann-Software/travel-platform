package com.travelplatform.service.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.service.gateway.model.FlightOffer;
import com.travelplatform.service.gateway.model.FlightSegment;
import com.travelplatform.service.gateway.model.FlightSlice;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Runs the mapper against a real Duffel test-mode response (IST to LHR, 20 Dec 2026).
 */
class DuffelOfferMapperTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static JsonNode sample;
    private final DuffelOfferMapper mapper = new DuffelOfferMapper("duffel");

    @BeforeAll
    static void loadSample() throws IOException {
        try (InputStream in = new ClassPathResource("mock/flights/IST-LHR.json").getInputStream()) {
            sample = OBJECT_MAPPER.readTree(in);
        }
    }

    @Test
    @DisplayName("Maps all 18 offers of the real sample response, all in EUR")
    void mapsAllOffers() {
        List<FlightOffer> offers = mapper.mapOffers(sample);

        assertThat(offers).hasSize(18);
        assertThat(offers).allSatisfy(offer -> {
            assertThat(offer.currency()).isEqualTo("EUR");
            assertThat(offer.provider()).isEqualTo("duffel");
            assertThat(offer.slices()).hasSize(1);
        });
    }

    @Test
    @DisplayName("Maps price, airline and expiry of the first offer")
    void mapsFirstOffer() {
        FlightOffer offer = mapper.mapOffers(sample).get(0);

        assertThat(offer.offerId()).isEqualTo("off_0350ZWOFheEwFUXrGJYzk8");
        assertThat(offer.airlineName()).isEqualTo("Iberia");
        assertThat(offer.airlineCode()).isEqualTo("IB");
        assertThat(offer.totalAmount()).isEqualByComparingTo(new BigDecimal("117.64"));
        assertThat(offer.baseAmount()).isEqualByComparingTo(new BigDecimal("99.69"));
        assertThat(offer.taxAmount()).isEqualByComparingTo(new BigDecimal("17.95"));
        assertThat(offer.expiresAt()).isEqualTo(Instant.parse("2026-11-20T00:46:48.441090Z"));
    }

    @Test
    @DisplayName("Converts local airport times to UTC using the airport time zones")
    void convertsTimesToUtc() {
        FlightSlice slice = mapper.mapOffers(sample).get(0).slices().get(0);
        FlightSegment segment = slice.segments().get(0);

        assertThat(segment.originCode()).isEqualTo("IST");
        assertThat(segment.originTimeZone()).isEqualTo("Europe/Istanbul");
        assertThat(segment.destinationCode()).isEqualTo("LHR");
        assertThat(segment.destinationTimeZone()).isEqualTo("Europe/London");
        // 14:42 in Istanbul (UTC+3) and 15:36 in London (UTC+0)
        assertThat(segment.departingAt()).isEqualTo(Instant.parse("2026-12-20T11:42:00Z"));
        assertThat(segment.arrivingAt()).isEqualTo(Instant.parse("2026-12-20T15:36:00Z"));
        assertThat(segment.flightNumber()).isEqualTo("IB3177");
        assertThat(segment.carrierName()).isEqualTo("Iberia");
        assertThat(segment.aircraft()).isNull();
        assertThat(slice.duration()).isEqualTo(Duration.parse("PT3H54M"));
    }

    @Test
    @DisplayName("UTC arrival is after departure and within 24 hours for every segment")
    void utcTimesAreConsistent() {
        for (FlightOffer offer : mapper.mapOffers(sample)) {
            for (FlightSlice slice : offer.slices()) {
                for (FlightSegment segment : slice.segments()) {
                    assertThat(Duration.between(segment.departingAt(), segment.arrivingAt()))
                            .isPositive()
                            .isLessThan(Duration.ofHours(24));
                }
            }
        }
    }

    @Test
    @DisplayName("Maps baggage and change/refund conditions of the fare")
    void mapsFareConditions() {
        List<FlightOffer> offers = mapper.mapOffers(sample);

        assertThat(offers).allSatisfy(offer -> {
            assertThat(offer.conditions()).isNotNull();
            assertThat(offer.conditions().checkedBags()).isBetween(0, 9);
            assertThat(offer.conditions().carryOnBags()).isBetween(0, 9);
        });
        assertThat(offers.stream().filter(o -> o.conditions().checkedBags() >= 1).count()).isEqualTo(13);
        assertThat(offers.stream().filter(o -> o.conditions().changeAllowed() == null).count()).isEqualTo(1);
        assertThat(offers.stream()
                .filter(o -> Boolean.TRUE.equals(o.conditions().changeAllowed()))
                .filter(o -> o.conditions().changePenalty() != null
                        && o.conditions().changePenalty().signum() == 0)
                .count()).isEqualTo(4);
    }

    @Test
    @DisplayName("Reports direct offers and connecting offers")
    void countsStops() {
        List<FlightOffer> offers = mapper.mapOffers(sample);

        assertThat(offers.stream().filter(o -> o.slices().get(0).stops() == 0).count()).isEqualTo(3);
        FlightOffer connecting = offers.stream()
                .filter(o -> o.offerId().equals("off_0350ZWPZIHT3yFGvdZJ5f6"))
                .findFirst().orElseThrow();
        assertThat(connecting.slices().get(0).stops()).isEqualTo(1);
        assertThat(connecting.slices().get(0).segments()).extracting(FlightSegment::destinationCode)
                .containsExactly("FRA", "LHR");
        assertThat(connecting.slices().get(0).duration()).isEqualTo(Duration.parse("PT6H15M"));
    }

    @Test
    @DisplayName("Fails with ProviderUnavailableException on a malformed response")
    void rejectsMalformedResponse() throws IOException {
        JsonNode noOffers = OBJECT_MAPPER.readTree("{\"data\":{}}");
        JsonNode missingTimeZone = OBJECT_MAPPER.readTree("""
                {"data":{"offers":[{"id":"off_1","total_amount":"10.00","total_currency":"EUR",
                "expires_at":"2026-12-01T10:00:00Z","owner":{"name":"A","iata_code":"AA"},
                "slices":[{"segments":[{"origin":{"iata_code":"IST"},"destination":{"iata_code":"LHR"}}]}]}]}}
                """);

        assertThatThrownBy(() -> mapper.mapOffers(noOffers)).isInstanceOf(ProviderUnavailableException.class);
        assertThatThrownBy(() -> mapper.mapOffers(missingTimeZone)).isInstanceOf(ProviderUnavailableException.class);
    }

    @Test
    void countsThePassengersTheOfferIsPricedFor() {
        ObjectNode offer = sample.path("data").path("offers").path(0).deepCopy();
        offer.putArray("passengers").addObject().put("type", "adult");
        offer.withArray("passengers").addObject().put("type", "child");

        assertThat(mapper.mapOffer(offer).passengerCount()).isEqualTo(2);

        offer.remove("passengers");
        assertThat(mapper.mapOffer(offer).passengerCount()).isNull();
    }
}
