package com.travelplatform.mapper;

import com.travelplatform.dto.request.PackageRequest;
import com.travelplatform.dto.response.HotelSummaryResponse;
import com.travelplatform.dto.response.PackageResponse;
import com.travelplatform.dto.response.RatingResponse;
import com.travelplatform.entity.Activity;
import com.travelplatform.entity.TravelPackage;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PackageMapperTest {

    @Test
    void mapsHotelDisplayNamesIntoPackageResponse() {
        TravelPackage travelPackage = TravelPackage.builder()
                .id(1L)
                .hotels(Set.of(new TravelPackage.PackageHotel(7L, (short) 2)))
                .build();
        HotelSummaryResponse hotel = HotelSummaryResponse.builder()
                .hotelId(7L)
                .name("Istanbul Grand Hotel")
                .build();

        PackageResponse response = new PackageMapper().toResponse(travelPackage, Map.of(7L, hotel));

        assertThat(response.getHotels())
                .extracting(PackageResponse.Hotel::getName)
                .containsExactly("Istanbul Grand Hotel");
    }

    @Test
    void mapsActivityCatalogDetailsAndOurRatingIntoPackageResponse() {
        TravelPackage travelPackage = TravelPackage.builder()
                .id(1L)
                .activities(Set.of(new TravelPackage.PackageActivity(12L, (short) 2)))
                .build();
        Activity activity = new Activity();
        activity.setId(12L);
        activity.setName("Bosphorus Cruise");
        activity.setCity("Istanbul");
        activity.setDescription("A guided cruise");
        activity.setDurationMinutes(90);
        activity.setPrice(new BigDecimal("35.00"));
        activity.setCurrency("EUR");
        RatingResponse rating = RatingResponse.builder().average(4.5).count(2).build();

        PackageResponse response = new PackageMapper().toResponse(
                travelPackage, Map.of(), Map.of(12L, activity), rating);

        assertThat(response.getOurRating().getAverage()).isEqualTo(4.5);
        assertThat(response.getOurRating().getCount()).isEqualTo(2);
        assertThat(response.getActivities()).singleElement().satisfies(item -> {
            assertThat(item.getName()).isEqualTo("Bosphorus Cruise");
            assertThat(item.getCity()).isEqualTo("Istanbul");
            assertThat(item.getDescription()).isEqualTo("A guided cruise");
            assertThat(item.getDayNumber()).isEqualTo((short) 2);
            assertThat(item.getDurationMinutes()).isEqualTo(90);
            assertThat(item.getPrice()).isEqualByComparingTo("35.00");
            assertThat(item.getCurrency()).isEqualTo("EUR");
        });
    }

    @Test
    void mapsPackageDeparturesIntoPackageResponse() {
        TravelPackage travelPackage = TravelPackage.builder()
                .id(1L)
                .departures(Set.of(
                        new TravelPackage.PackageDeparture(LocalDate.of(2030, 1, 10), 20),
                        new TravelPackage.PackageDeparture(LocalDate.of(2029, 12, 1), 15)))
                .build();

        PackageResponse response = new PackageMapper().toResponse(travelPackage);

        assertThat(response.getDepartures())
                .extracting(PackageResponse.Departure::getDepartureDate)
                .containsExactly(LocalDate.of(2029, 12, 1), LocalDate.of(2030, 1, 10));
        assertThat(response.getDepartures())
                .extracting(PackageResponse.Departure::getCapacity)
                .containsExactly(15, 20);
    }

    @Test
    void mapsMultiplePackageFlightsInItineraryOrderWithOptionalIds() {
        TravelPackage travelPackage = TravelPackage.builder()
                .id(1L)
                .flights(List.of(
                        new TravelPackage.PackageFlight(null, "IST", "FCO", "ITA Airways"),
                        new TravelPackage.PackageFlight(42L, "FCO", "IST", null)))
                .build();

        PackageResponse response = new PackageMapper().toResponse(travelPackage);

        assertThat(response.getFlights())
                .extracting(PackageResponse.Flight::getFlightId)
                .containsExactly(null, 42L);
        assertThat(response.getFlights())
                .extracting(PackageResponse.Flight::getOrigin)
                .containsExactly("IST", "FCO");
        assertThat(response.getFlightOrigin()).isEqualTo("IST");
        assertThat(response.getFlightDestination()).isEqualTo("FCO");
    }

    @Test
    void mapsLegacySingleFlightFieldsIntoTheNewFlightList() {
        TravelPackage travelPackage = TravelPackage.builder()
                .id(1L)
                .flightOrigin("IST")
                .flightDestination("FCO")
                .airline("ITA Airways")
                .build();

        PackageResponse response = new PackageMapper().toResponse(travelPackage);

        assertThat(response.getFlights()).singleElement().satisfies(flight -> {
            assertThat(flight.getFlightId()).isNull();
            assertThat(flight.getOrigin()).isEqualTo("IST");
            assertThat(flight.getDestination()).isEqualTo("FCO");
            assertThat(flight.getAirline()).isEqualTo("ITA Airways");
        });
    }

    @Test
    void mapsFlightIdsAndManualDetailsFromPackageRequest() {
        PackageRequest request = new PackageRequest();
        request.setTitle("Rome");
        request.setDestination("Rome");
        request.setFlights(List.of(
                flight(null, "IST", "FCO", "ITA Airways"),
                flight(42L, "FCO", "IST", null)));

        TravelPackage travelPackage = new PackageMapper().toEntity(request);

        assertThat(travelPackage.getFlights())
                .extracting(TravelPackage.PackageFlight::getFlightId)
                .containsExactly(null, 42L);
        assertThat(travelPackage.getFlightOrigin()).isEqualTo("IST");
    }

    private static PackageRequest.FlightRequest flight(
            Long flightId, String origin, String destination, String airline) {
        PackageRequest.FlightRequest flight = new PackageRequest.FlightRequest();
        flight.setFlightId(flightId);
        flight.setOrigin(origin);
        flight.setDestination(destination);
        flight.setAirline(airline);
        return flight;
    }
}
