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
    void mapsPackageCoverOnCreateUpdateAndResponse() {
        PackageMapper mapper = new PackageMapper();
        PackageRequest request = new PackageRequest();
        request.setTitle("Rome");
        request.setDestination("Rome");
        request.setPricePerPerson(new BigDecimal("100.00"));
        request.setCoverImageUrl("/uploads/cover.jpg");

        TravelPackage travelPackage = mapper.toEntity(request);
        assertThat(mapper.toResponse(travelPackage).getCoverImageUrl()).isEqualTo("/uploads/cover.jpg");

        request.setCoverImageUrl("https://example.com/new.jpg");
        mapper.updateEntity(travelPackage, request);
        assertThat(mapper.toResponse(travelPackage).getCoverImageUrl()).isEqualTo("https://example.com/new.jpg");

        request.setCoverImageUrl(null);
        mapper.updateEntity(travelPackage, request);
        assertThat(mapper.toResponse(travelPackage).getCoverImageUrl()).isNull();
    }

    @Test
    void mapsHotelDisplayNamesIntoPackageResponse() {
        TravelPackage travelPackage = TravelPackage.builder()
                .id(1L)
                .pricePerPerson(new BigDecimal("100.00"))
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
                .pricePerPerson(new BigDecimal("100.00"))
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
                .pricePerPerson(new BigDecimal("100.00"))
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
                .pricePerPerson(new BigDecimal("100.00"))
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
    void mapsTheSharedDisplayOrderAcrossFlightsHotelsAndActivities() {
        TravelPackage travelPackage = TravelPackage.builder()
                .id(1L)
                .pricePerPerson(new BigDecimal("100.00"))
                .flights(List.of(
                        new TravelPackage.PackageFlight(null, "IST", "FCO", "ITA Airways", 2),
                        new TravelPackage.PackageFlight(42L, "FCO", "IST", null, 4)))
                .hotels(Set.of(
                        new TravelPackage.PackageHotel(7L, (short) 2, 0),
                        new TravelPackage.PackageHotel(8L, (short) 1, 3)))
                .activities(Set.of(
                        new TravelPackage.PackageActivity(12L, (short) 2, 5),
                        new TravelPackage.PackageActivity(4L, (short) 1, 1)))
                .build();

        PackageResponse response = new PackageMapper().toResponse(travelPackage);

        assertThat(response.getHotels())
                .extracting(PackageResponse.Hotel::getDisplayOrder)
                .containsExactly(0, 3);
        assertThat(response.getFlights())
                .extracting(PackageResponse.Flight::getDisplayOrder)
                .containsExactly(2, 4);
        assertThat(response.getActivities())
                .extracting(PackageResponse.Activity::getDisplayOrder)
                .containsExactly(1, 5);
    }

    @Test
    void mapsLegacySingleFlightFieldsIntoTheNewFlightList() {
        TravelPackage travelPackage = TravelPackage.builder()
                .id(1L)
                .pricePerPerson(new BigDecimal("100.00"))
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

    @Test
    void mapsSelectedFlightOfferAndSnapshot() {
        PackageRequest.FlightRequest selected = new PackageRequest.FlightRequest();
        selected.setSource("MOCK");
        selected.setOfferId("offer-123");
        selected.setOrigin("IST");
        selected.setDestination("FCO");
        selected.setAirline("ITA Airways");
        selected.setFlightNumber("AZ123");
        selected.setDepartureAt("2030-01-15T08:30:00");
        selected.setArrivalAt("2030-01-15T10:45:00");
        selected.setDurationMinutes(135);
        selected.setStops(0);
        selected.setDisplayOrder(0);
        PackageRequest request = new PackageRequest();
        request.setTitle("Rome");
        request.setDestination("Rome");
        request.setFlights(List.of(selected));
        request.setPricePerPerson(new BigDecimal("100.00"));

        TravelPackage travelPackage = new PackageMapper().toEntity(request);
        PackageResponse response = new PackageMapper().toResponse(travelPackage);

        assertThat(response.getFlights()).singleElement().satisfies(flight -> {
            assertThat(flight.getSource()).isEqualTo("MOCK");
            assertThat(flight.getOfferId()).isEqualTo("offer-123");
            assertThat(flight.getFlightNumber()).isEqualTo("AZ123");
            assertThat(flight.getDepartureAt()).isEqualTo("2030-01-15T08:30:00");
            assertThat(flight.getArrivalAt()).isEqualTo("2030-01-15T10:45:00");
            assertThat(flight.getDurationMinutes()).isEqualTo(135);
            assertThat(flight.getStops()).isZero();
        });
    }

    @Test
    void mapsLegacyAndExplicitTwoAdultPricesAfterDiscount() {
        TravelPackage travelPackage = TravelPackage.builder()
                .pricePerPerson(new BigDecimal("100.00"))
                .discountPercent((short) 10)
                .build();
        PackageMapper mapper = new PackageMapper();
        assertThat(mapper.toResponse(travelPackage).getDoublePriceTotal()).isEqualByComparingTo("180.00");

        travelPackage.setDoublePriceTotal(new BigDecimal("150.00"));
        assertThat(mapper.toResponse(travelPackage).getDoublePriceTotal()).isEqualByComparingTo("135.00");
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
