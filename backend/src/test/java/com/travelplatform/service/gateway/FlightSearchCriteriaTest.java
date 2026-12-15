package com.travelplatform.service.gateway;

import com.travelplatform.service.gateway.model.CabinClass;
import com.travelplatform.service.gateway.model.FlightSearchCriteria;
import com.travelplatform.exception.BadRequestException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FlightSearchCriteriaTest {

    private static final LocalDate DEPARTURE = LocalDate.of(2026, 12, 20);

    @Test
    @DisplayName("Normalizes IATA codes and defaults the cabin class to economy")
    void normalizesInput() {
        FlightSearchCriteria criteria = new FlightSearchCriteria(" ist ", "lhr", DEPARTURE, null, 1, null);

        assertThat(criteria.origin()).isEqualTo("IST");
        assertThat(criteria.destination()).isEqualTo("LHR");
        assertThat(criteria.cabinClass()).isEqualTo(CabinClass.ECONOMY);
        assertThat(criteria.isRoundTrip()).isFalse();
    }

    @Test
    @DisplayName("Accepts a round trip when the return date is on or after the departure date")
    void acceptsRoundTrip() {
        FlightSearchCriteria criteria =
                new FlightSearchCriteria("IST", "LHR", DEPARTURE, DEPARTURE.plusDays(7), 2, CabinClass.BUSINESS);

        assertThat(criteria.isRoundTrip()).isTrue();
        assertThat(criteria.adults()).isEqualTo(2);
    }

    @Test
    @DisplayName("Rejects codes that are not 3 letters")
    void rejectsInvalidCodes() {
        assertThatThrownBy(() -> new FlightSearchCriteria("ISTANBUL", "LHR", DEPARTURE, null, 1, null))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new FlightSearchCriteria("IST", null, DEPARTURE, null, 1, null))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new FlightSearchCriteria("I5T", "LHR", DEPARTURE, null, 1, null))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("Rejects identical origin and destination")
    void rejectsSameAirport() {
        assertThatThrownBy(() -> new FlightSearchCriteria("IST", "ist", DEPARTURE, null, 1, null))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("Rejects a missing departure date and a return date before departure")
    void rejectsBadDates() {
        assertThatThrownBy(() -> new FlightSearchCriteria("IST", "LHR", null, null, 1, null))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new FlightSearchCriteria("IST", "LHR", DEPARTURE, DEPARTURE.minusDays(1), 1, null))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("Rejects passenger counts outside 1..9")
    void rejectsBadPassengerCount() {
        assertThatThrownBy(() -> new FlightSearchCriteria("IST", "LHR", DEPARTURE, null, 0, null))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new FlightSearchCriteria("IST", "LHR", DEPARTURE, null, 10, null))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("Accepts children and infants and counts every traveller")
    void acceptsChildrenAndInfants() {
        FlightSearchCriteria criteria =
                new FlightSearchCriteria("IST", "LHR", DEPARTURE, null, 2, 2, 1, null);

        assertThat(criteria.children()).isEqualTo(2);
        assertThat(criteria.infants()).isEqualTo(1);
        assertThat(criteria.passengerCount()).isEqualTo(5);
        assertThat(new FlightSearchCriteria("IST", "LHR", DEPARTURE, null, 2, null).passengerCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("Rejects negative counts, more than 9 seats and more infants than adults")
    void rejectsBadPassengerMix() {
        assertThatThrownBy(() -> new FlightSearchCriteria("IST", "LHR", DEPARTURE, null, 1, -1, 0, null))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new FlightSearchCriteria("IST", "LHR", DEPARTURE, null, 1, 0, -1, null))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new FlightSearchCriteria("IST", "LHR", DEPARTURE, null, 5, 5, 0, null))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new FlightSearchCriteria("IST", "LHR", DEPARTURE, null, 1, 0, 2, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("infant");
    }
}
