package com.travelplatform.mapper;

import com.travelplatform.dto.request.PackageRequest;
import com.travelplatform.dto.response.HotelSummaryResponse;
import com.travelplatform.dto.response.PackageResponse;
import com.travelplatform.dto.response.RatingResponse;
import com.travelplatform.entity.Activity;
import com.travelplatform.entity.TravelPackage;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

@Component
public class PackageMapper {

    public TravelPackage toEntity(PackageRequest request) {
        List<TravelPackage.PackageFlight> flights = toFlights(request);
        TravelPackage.PackageFlight firstFlight = firstFlight(flights);
        return TravelPackage.builder()
                .title(request.getTitle().trim())
                .destination(request.getDestination().trim())
                .description(request.getDescription())
                .durationDays(request.getDurationDays())
                .pricePerPerson(request.getPricePerPerson())
                .currency(request.getCurrency())
                .flightOrigin(firstFlight == null ? null : firstFlight.getOrigin())
                .flightDestination(firstFlight == null ? null : firstFlight.getDestination())
                .airline(firstFlight == null ? null : firstFlight.getAirline())
                .flights(new ArrayList<>(flights))
                .active(true)
                .departures(new LinkedHashSet<>())
                .hotels(new LinkedHashSet<>())
                .activities(new LinkedHashSet<>())
                .build();
    }

    public void updateEntity(TravelPackage travelPackage, PackageRequest request) {
        List<TravelPackage.PackageFlight> flights = toFlights(request);
        TravelPackage.PackageFlight firstFlight = firstFlight(flights);
        travelPackage.setTitle(request.getTitle().trim());
        travelPackage.setDestination(request.getDestination().trim());
        travelPackage.setDescription(request.getDescription());
        travelPackage.setDurationDays(request.getDurationDays());
        travelPackage.setPricePerPerson(request.getPricePerPerson());
        travelPackage.setCurrency(request.getCurrency());
        travelPackage.setFlightOrigin(firstFlight == null ? null : firstFlight.getOrigin());
        travelPackage.setFlightDestination(firstFlight == null ? null : firstFlight.getDestination());
        travelPackage.setAirline(firstFlight == null ? null : firstFlight.getAirline());
        travelPackage.setFlights(new ArrayList<>(flights));
    }

    public PackageResponse toResponse(TravelPackage travelPackage) {
        return toResponse(travelPackage, Collections.emptyMap(), Collections.emptyMap(), noRating());
    }

    public PackageResponse toResponse(
            TravelPackage travelPackage,
            Map<Long, HotelSummaryResponse> hotelDetails) {
        return toResponse(travelPackage, hotelDetails, Collections.emptyMap(), noRating());
    }

    public PackageResponse toResponse(
            TravelPackage travelPackage,
            Map<Long, HotelSummaryResponse> hotelDetails,
            Map<Long, Activity> activityDetails,
            RatingResponse ourRating) {
        List<TravelPackage.PackageFlight> flights = responseFlights(travelPackage);
        TravelPackage.PackageFlight firstFlight = firstFlight(flights);
        return PackageResponse.builder()
                .id(travelPackage.getId())
                .title(travelPackage.getTitle())
                .destination(travelPackage.getDestination())
                .description(travelPackage.getDescription())
                .durationDays(travelPackage.getDurationDays())
                .pricePerPerson(travelPackage.getPricePerPerson())
                .currency(travelPackage.getCurrency())
                .flightOrigin(firstFlight == null ? null : firstFlight.getOrigin())
                .flightDestination(firstFlight == null ? null : firstFlight.getDestination())
                .airline(firstFlight == null ? null : firstFlight.getAirline())
                .flights(flights.stream()
                        .map(flight -> PackageResponse.Flight.builder()
                                .flightId(flight.getFlightId())
                                .source(flight.getSource())
                                .offerId(flight.getOfferId())
                                .origin(flight.getOrigin())
                                .destination(flight.getDestination())
                                .airline(flight.getAirline())
                                .flightNumber(flight.getFlightNumber())
                                .departureAt(flight.getDepartureAt())
                                .arrivalAt(flight.getArrivalAt())
                                .durationMinutes(flight.getDurationMinutes())
                                .stops(flight.getStops())
                                .displayOrder(flight.getDisplayOrder())
                                .build())
                        .toList())
                .departures(travelPackage.getDepartures() == null
                        ? Collections.emptyList()
                        : travelPackage.getDepartures().stream()
                                .map(departure -> PackageResponse.Departure.builder()
                                        .departureDate(departure.getDepartureDate())
                                        .capacity(departure.getCapacity())
                                        .build())
                                .sorted(java.util.Comparator.comparing(
                                        PackageResponse.Departure::getDepartureDate))
                                .toList())
                .ourRating(ourRating == null ? noRating() : ourRating)
                .hotels(travelPackage.getHotels() == null
                        ? Collections.emptyList()
                        : travelPackage.getHotels().stream()
                                .map(hotel -> {
                                    HotelSummaryResponse details = hotelDetails.get(hotel.getHotelId());
                                    return PackageResponse.Hotel.builder()
                                            .hotelId(hotel.getHotelId())
                                            .name(details == null ? null : details.getName())
                                            .nights(hotel.getNights())
                                            .displayOrder(hotel.getDisplayOrder())
                                            .build();
                                })
                                .sorted(java.util.Comparator.comparing(
                                        PackageResponse.Hotel::getDisplayOrder))
                                .toList())
                .activities(travelPackage.getActivities() == null
                        ? Collections.emptyList()
                        : travelPackage.getActivities().stream()
                                .map(packageActivity -> {
                                    Activity activity = activityDetails.get(packageActivity.getActivityId());
                                    return PackageResponse.Activity.builder()
                                            .activityId(packageActivity.getActivityId())
                                            .name(activity == null ? null : activity.getName())
                                            .city(activity == null ? null : activity.getCity())
                                            .description(activity == null ? null : activity.getDescription())
                                            .dayNumber(packageActivity.getDayNumber())
                                            .durationMinutes(activity == null ? null : activity.getDurationMinutes())
                                            .price(activity == null ? null : activity.getPrice())
                                            .currency(activity == null ? null : activity.getCurrency())
                                            .displayOrder(packageActivity.getDisplayOrder())
                                            .build();
                                })
                                .sorted(java.util.Comparator.comparing(
                                        PackageResponse.Activity::getDisplayOrder))
                                .toList())
                .build();
    }

    private static List<TravelPackage.PackageFlight> toFlights(PackageRequest request) {
        if (request.getFlights() == null) {
            if (isBlank(request.getFlightOrigin())
                    && isBlank(request.getFlightDestination())
                    && isBlank(request.getAirline())) {
                return List.of();
            }
            return List.of(new TravelPackage.PackageFlight(
                    null,
                    clean(request.getFlightOrigin()),
                    clean(request.getFlightDestination()),
                    clean(request.getAirline())));
        }

        return IntStream.range(0, request.getFlights().size())
                .mapToObj(index -> {
                    PackageRequest.FlightRequest flight = request.getFlights().get(index);
                    return new TravelPackage.PackageFlight(
                        flight.getFlightId(),
                        clean(flight.getSource()),
                        clean(flight.getOfferId()),
                        clean(flight.getOrigin()),
                        clean(flight.getDestination()),
                        clean(flight.getAirline()),
                        clean(flight.getFlightNumber()),
                        clean(flight.getDepartureAt()),
                        clean(flight.getArrivalAt()),
                        flight.getDurationMinutes(),
                        flight.getStops(),
                        flight.getDisplayOrder() == null ? index : flight.getDisplayOrder());
                })
                .sorted(java.util.Comparator.comparing(TravelPackage.PackageFlight::getDisplayOrder))
                .toList();
    }

    private static List<TravelPackage.PackageFlight> responseFlights(TravelPackage travelPackage) {
        if (travelPackage.getFlights() != null && !travelPackage.getFlights().isEmpty()) {
            return travelPackage.getFlights();
        }
        if (isBlank(travelPackage.getFlightOrigin())
                && isBlank(travelPackage.getFlightDestination())
                && isBlank(travelPackage.getAirline())) {
            return List.of();
        }
        return List.of(new TravelPackage.PackageFlight(
                null,
                clean(travelPackage.getFlightOrigin()),
                clean(travelPackage.getFlightDestination()),
                clean(travelPackage.getAirline()),
                0));
    }

    private static TravelPackage.PackageFlight firstFlight(List<TravelPackage.PackageFlight> flights) {
        return flights.isEmpty() ? null : flights.get(0);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String clean(String value) {
        return isBlank(value) ? null : value.trim();
    }

    private static RatingResponse noRating() {
        return RatingResponse.builder().average(null).count(0).build();
    }
}
