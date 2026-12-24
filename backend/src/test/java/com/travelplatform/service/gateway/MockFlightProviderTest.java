package com.travelplatform.service.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.service.gateway.model.FlightOffer;
import com.travelplatform.service.gateway.model.FlightSearchCriteria;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class MockFlightProviderTest {

    private final MockFlightProvider provider = new MockFlightProvider(new ObjectMapper());

    @Test
    @DisplayName("Returns the sample offers for a known route, labelled as mock data")
    void searchKnownRoute() {
        List<FlightOffer> offers = provider.search(
                new FlightSearchCriteria("IST", "LHR", LocalDate.of(2026, 12, 20), null, 1, null));

        assertThat(offers).hasSize(18);
        assertThat(offers).allSatisfy(offer -> assertThat(offer.provider()).isEqualTo("mock"));
    }

    @Test
    @DisplayName("Returns no offers for a route without a sample file")
    void searchUnknownRoute() {
        List<FlightOffer> offers = provider.search(
                new FlightSearchCriteria("IST", "JFK", LocalDate.of(2026, 12, 20), null, 1, null));

        assertThat(offers).isEmpty();
    }

    @Test
    @DisplayName("Finds a sample offer by id and returns empty for an unknown id")
    void getOffer() {
        Optional<FlightOffer> found = provider.getOffer("off_0350ZWOFheEwFUXrGJYzk8");

        assertThat(found).isPresent();
        assertThat(found.get().airlineCode()).isEqualTo("IB");
        assertThat(provider.getOffer("off_does_not_exist")).isEmpty();
    }

    @Test
    void sampleOffersDoNotSayHowManyTheyAreFor() {
        assertThat(provider.getOffer("off_0350ZWOFheEwFUXrGJYzk8")).get()
                .satisfies(offer -> assertThat(offer.passengerCount()).isNull());
    }
}
