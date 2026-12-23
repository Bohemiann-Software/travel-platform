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
                .coverImageUrl(request.getCoverImageUrl())
                .durationDays(request.getDurationDays())
                .pricePerPerson(request.getPricePerPerson())
                .doublePriceTotal(request.getDoublePriceTotal())
                .componentCosts(request.getComponentCosts())
                .currency(request.getCurrency())
                .flightOrigin(firstFlight == null ? null : firstFlight.getOrigin())
                .flightDestination(firstFlight == null ? null : firstFlight.getDestination())
                .airline(firstFlight == null ? null : firstFlight.getAirline())
                .flights(new ArrayList<>(flights))
                .featured(Boolean.TRUE.equals(request.getFeatured()))
                .discountPercent(request.getDiscountPercent())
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
        travelPackage.setCoverImageUrl(request.getCoverImageUrl());
        travelPackage.setDurationDays(request.getDurationDays());
        travelPackage.setPricePerPerson(request.getPricePerPerson());
        travelPackage.setDoublePriceTotal(request.getDoublePriceTotal());
        travelPackage.setComponentCosts(request.getComponentCosts());
        travelPackage.setCurrency(request.getCurrency());
        travelPackage.setFlightOrigin(firstFlight == null ? null : firstFlight.getOrigin());
        travelPackage.setFlightDestination(firstFlight == null ? null : firstFlight.getDestination());
        travelPackage.setAirline(firstFlight == null ? null : firstFlight.getAirline());
        travelPackage.setFlights(new ArrayList<>(flights));
        travelPackage.setFeatured(Boolean.TRUE.equals(request.getFeatured()));
        travelPackage.setDiscountPercent(request.getDiscountPercent());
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
                .coverImageUrl(travelPackage.getCoverImageUrl())
                .durationDays(travelPackage.getDurationDays())
                .pricePerPerson(travelPackage.effectivePricePerPerson())
                .doublePriceTotal(travelPackage.getDoublePriceTotal() == null
                        ? travelPackage.effectivePricePerPerson().multiply(java.math.BigDecimal.valueOf(2))
                        : travelPackage.effectivePrice(travelPackage.getDoublePriceTotal()))
                .originalDoublePriceTotal(travelPackage.getDoublePriceTotal())
                .originalPricePerPerson(
                        travelPackage.getDiscountPercent() != null && travelPackage.getDiscountPercent() > 0
                                ? travelPackage.getPricePerPerson() : null)
                .currency(travelPackage.getCurrency())
                .originCountryCode(firstFlight == null ? null
                        : com.travelplatform.service.AirportCountries.countryOfOrigin(firstFlight.getOrigin()).orElse(null))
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
                .startingOptions(travelPackage.getStartingOptions() == null
                        ? Collections.emptyList()
                        : travelPackage.getStartingOptions().stream()
                                .map(option -> PackageResponse.StartingOption.builder()
                                        .key(option.getKey())
                                        .countryCode(com.travelplatform.service.AirportCountries
                                                .countryOf(option.getOrigin()).orElse(null))
                                        .departureDate(option.getDepartureDate())
                                        .capacity(option.getCapacity())
                                        .pricePerPerson(travelPackage.effectivePrice(option.getPricePerPerson()))
                                        .doublePriceTotal(option.getDoublePriceTotal() == null
                                                ? travelPackage.effectivePrice(option.getPricePerPerson()).multiply(java.math.BigDecimal.valueOf(2))
                                                : travelPackage.effectivePrice(option.getDoublePriceTotal()))
                                        .originalDoublePriceTotal(option.getDoublePriceTotal())
                                        .originalPricePerPerson(travelPackage.getDiscountPercent() == null
                                                ? null : option.getPricePerPerson())
                                        .flight(PackageResponse.Flight.builder()
                                                .source(option.getSource())
                                                .offerId(option.getOfferId())
                                                .origin(option.getOrigin())
                                                .destination(option.getDestination())
                                                .airline(option.getAirline())
                                                .flightNumber(option.getFlightNumber())
                                                .departureAt(option.getDepartureAt())
                                                .arrivalAt(option.getArrivalAt())
                                                .durationMinutes(option.getDurationMinutes())
                                                .stops(option.getStops())
                                                .build())
                                        .returnFlight(toReturnFlightResponse(option.getReturnFlight()))
                                        .build())
                                .sorted(java.util.Comparator.comparing(PackageResponse.StartingOption::getDepartureDate)
                                        .thenComparing(PackageResponse.StartingOption::getKey))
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
                                            .latitude(hotel.getLatitude())
                                            .longitude(hotel.getLongitude())
                                            .startTime(hotel.getStartTime() == null ? null : hotel.getStartTime().toString())
                                            .description(hotel.getDescription())
                                            .photoUrls(splitUrls(hotel.getPhotoUrls()))
                                            .source(details == null ? null : details.getSource())
                                            .externalId(details == null ? null : details.getExternalId())
                                            .city(details == null ? null : details.getCity())
                                            .countryCode(details == null ? null : details.getCountryCode())
                                            .address(details == null ? null : details.getAddress())
                                            .stars(details == null ? null : details.getStars())
                                            .mainPhotoUrl(details == null ? null : details.getMainPhotoUrl())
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
                                            .description(packageActivity.getDescription() != null
                                                    && !packageActivity.getDescription().isBlank()
                                                    ? packageActivity.getDescription()
                                                    : (activity == null ? null : activity.getDescription()))
                                            .photoUrls(splitUrls(packageActivity.getPhotoUrls()))
                                            .dayNumber(packageActivity.getDayNumber())
                                            .durationMinutes(activity == null ? null : activity.getDurationMinutes())
                                            .price(activity == null ? null : activity.getPrice())
                                            .currency(activity == null ? null : activity.getCurrency())
                                            .displayOrder(packageActivity.getDisplayOrder())
                                            .latitude(packageActivity.getLatitude())
                                            .longitude(packageActivity.getLongitude())
                                            .startTime(packageActivity.getStartTime() == null
                                                    ? null
                                                    : packageActivity.getStartTime().toString())
                                            .build();
                                })
                                .sorted(java.util.Comparator.comparing(
                                        PackageResponse.Activity::getDisplayOrder))
                                .toList())
                .featured(travelPackage.isFeatured())
                .discountPercent(travelPackage.getDiscountPercent())
                .days(travelPackage.getDays() == null
                        ? Collections.emptyList()
                        : travelPackage.getDays().stream()
                                .map(day -> PackageResponse.Day.builder()
                                        .dayNumber(day.getDayNumber())
                                        .title(day.getTitle())
                                        .body(day.getBody())
                                        .build())
                                .sorted(java.util.Comparator.comparing(PackageResponse.Day::getDayNumber))
                                .toList())
                .build();
    }

    private PackageResponse.Flight toReturnFlightResponse(TravelPackage.ReturnFlight flight) {
        if (flight == null) return null;
        return PackageResponse.Flight.builder()
                .source(flight.getSource()).offerId(flight.getOfferId())
                .origin(flight.getOrigin()).destination(flight.getDestination())
                .airline(flight.getAirline()).flightNumber(flight.getFlightNumber())
                .departureAt(flight.getDepartureAt()).arrivalAt(flight.getArrivalAt())
                .durationMinutes(flight.getDurationMinutes()).stops(flight.getStops()).build();
    }

    /** The photo addresses kept one on each line, as a list. */
    public static List<String> splitUrls(String stored) {
        if (stored == null || stored.isBlank()) {
            return Collections.emptyList();
        }
        return java.util.Arrays.stream(stored.split("\\R"))
                .map(String::trim)
                .filter(line -> !line.isEmpty())
                .toList();
    }

    /** The photo addresses of a request, kept one on each line. */
    public static String joinUrls(List<String> urls) {
        if (urls == null || urls.isEmpty()) {
            return null;
        }
        String joined = urls.stream()
                .filter(url -> url != null && !url.isBlank())
                .map(String::trim)
                .collect(java.util.stream.Collectors.joining("\n"));
        return joined.isEmpty() ? null : joined;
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
