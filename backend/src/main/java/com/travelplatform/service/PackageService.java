package com.travelplatform.service;

import com.travelplatform.config.BookingProperties;
import com.travelplatform.entity.BookingStatus;
import org.springframework.security.core.AuthenticationException;
import com.travelplatform.dto.request.PackageRequest;
import com.travelplatform.dto.response.HotelSummaryResponse;
import com.travelplatform.dto.response.PackageResponse;
import com.travelplatform.dto.response.RatingResponse;
import com.travelplatform.entity.Activity;
import com.travelplatform.entity.ReviewStatus;
import com.travelplatform.entity.TravelPackage;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.mapper.PackageMapper;
import com.travelplatform.repository.ActivityRepository;
import com.travelplatform.repository.BookingRepository;
import com.travelplatform.repository.ReviewRepository;
import com.travelplatform.repository.TravelPackageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PackageService {

    private final TravelPackageRepository travelPackageRepository;
    private final PackageMapper packageMapper;
    private final JdbcTemplate jdbcTemplate;
    private final HotelService hotelService;
    private final ActivityRepository activityRepository;
    private final ReviewRepository reviewRepository;
    private final BookingProperties bookingProperties;
    private final Clock clock;
    private final PackageCapacityService packageCapacityService;
    private final BookingRepository bookingRepository;
    private final CurrentUserProvider currentUserProvider;

    @Value("${app.currency:EUR}")
    private String systemCurrency = "EUR";

    public List<PackageResponse> search(String destination, String keyword) {
        String normalizedDestination = normalizeFilter(destination);
        String normalizedKeyword = normalizeFilter(keyword);
        LocalDate today = today();

        List<TravelPackage> packages = travelPackageRepository.findByActiveTrueOrderByTitleAsc().stream()
                .filter(travelPackage -> hasUpcomingDeparture(travelPackage, today))
                .filter(travelPackage -> normalizedDestination == null
                        || containsIgnoreCase(travelPackage.getDestination(), normalizedDestination))
                .filter(travelPackage -> normalizedKeyword == null
                        || containsIgnoreCase(travelPackage.getTitle(), normalizedKeyword)
                        || containsIgnoreCase(travelPackage.getDescription(), normalizedKeyword)
                        || containsIgnoreCase(travelPackage.getDestination(), normalizedKeyword))
                .toList();
        return toResponses(packages);
    }

    private void validateDepartures(PackageRequest request) {
        if (request.getDepartures() == null || request.getDepartures().isEmpty()) {
            throw new BadRequestException("A package needs at least one departure date and capacity");
        }

        LocalDate today = today();
        Set<LocalDate> departureDates = new HashSet<>();
        for (PackageRequest.DepartureRequest departure : request.getDepartures()) {
            if (departure == null || departure.getDepartureDate() == null) {
                throw new BadRequestException("Each package departure needs a departure date");
            }
            if (!departure.getDepartureDate().isAfter(today)) {
                throw new BadRequestException("Package departure dates must be in the future");
            }
            if (departure.getCapacity() == null || departure.getCapacity() < 1) {
                throw new BadRequestException("Package departure capacity must be positive");
            }
            if (!departureDates.add(departure.getDepartureDate())) {
                throw new BadRequestException("A departure date can only be added once to a package");
            }
        }
    }

    private boolean hasUpcomingDeparture(TravelPackage travelPackage, LocalDate today) {
        Set<TravelPackage.PackageDeparture> departures = travelPackage.getDepartures();
        return departures != null
                && departures.stream().anyMatch(departure -> departure.getDepartureDate().isAfter(today));
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(ZoneId.of(bookingProperties.getServiceZone())));
    }

    public PackageResponse getById(Long id) {
        TravelPackage travelPackage = travelPackageRepository.findByIdAndActiveTrue(id)
                .filter(found -> hasUpcomingDeparture(found, today()))
                .orElse(null);
        // A package that left is taken off sale, but its travellers still need its days and its reviews.
        boolean offSale = travelPackage == null;
        if (offSale) {
            travelPackage = travelPackageRepository.findById(id)
                    .filter(found -> travelledOn(id))
                    .orElseThrow(() -> new ResourceNotFoundException("Package not found with id: " + id));
        }
        Map<Long, HotelSummaryResponse> hotelDetails = new LinkedHashMap<>();
        if (travelPackage.getHotels() != null) {
            for (TravelPackage.PackageHotel hotel : travelPackage.getHotels()) {
                hotelDetails.put(hotel.getHotelId(), hotelService.getStoredHotel(hotel.getHotelId()));
            }
        }
        Map<Long, Activity> activityDetails = activityDetails(List.of(travelPackage));
        RatingResponse ourRating = ReviewService.toRating(
                reviewRepository.aggregateForPackage(id, ReviewStatus.PUBLISHED));
        PackageResponse response =
                packageMapper.toResponse(travelPackage, hotelDetails, activityDetails, ourRating);
        packageCapacityService.addRemainingSeats(id, response.getDepartures());
        packageCapacityService.addStartingOptionSeats(List.of(response));
        if (offSale) {
            response.setDepartures(List.of());
            response.setStartingOptions(List.of());
        }
        return response;
    }

    /** Whether the signed-in traveller has a paid booking of this package; false for a guest. */
    private boolean travelledOn(Long packageId) {
        Long userId;
        try {
            userId = currentUserProvider.currentUserId();
        } catch (AuthenticationException guest) {
            return false;
        }
        return bookingRepository.existsByUserIdAndPackageIdAndStatusIn(
                userId, packageId, List.of(BookingStatus.CONFIRMED, BookingStatus.COMPLETED));
    }

    @Transactional
    public int deactivateDepartedPackages() {
        return travelPackageRepository.deactivatePackagesWithoutUpcomingDepartures(today());
    }

    @Transactional
    public PackageResponse create(PackageRequest request) {
        validateCurrency(request);
        validateFlights(request);
        validateItemOrders(request);
        validateReferences(request);
        validateDepartures(request);
        validateStartingOptions(request, null);
        TravelPackage travelPackage = packageMapper.toEntity(request);
        replaceReferences(travelPackage, request);
        TravelPackage saved = travelPackageRepository.save(travelPackage);
        return getById(saved.getId());
    }

    @Transactional
    public PackageResponse update(Long id, PackageRequest request) {
        validateCurrency(request);
        validateFlights(request);
        validateItemOrders(request);
        validateReferences(request);
        validateDepartures(request);
        TravelPackage travelPackage = travelPackageRepository.findByIdForUpdate(id)
                .filter(TravelPackage::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Package not found with id: " + id));
        validateStartingOptions(request, travelPackage);
        packageMapper.updateEntity(travelPackage, request);
        replaceReferences(travelPackage, request);
        TravelPackage saved = travelPackageRepository.save(travelPackage);
        return getById(saved.getId());
    }

    @Transactional
    public void delete(Long id) {
        TravelPackage travelPackage = getActiveEntity(id);
        travelPackage.setActive(false);
        travelPackageRepository.save(travelPackage);
    }

    private TravelPackage getActiveEntity(Long id) {
        return travelPackageRepository.findByIdAndActiveTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException("Package not found with id: " + id));
    }

    @Transactional(readOnly = true)
    public com.travelplatform.entity.PackageCostSnapshot getComponentCosts(Long id) {
        return getActiveEntity(id).getComponentCosts();
    }

    private void replaceReferences(TravelPackage travelPackage, PackageRequest request) {
        if (request.getStartingOptions() != null) {
            travelPackage.setStartingOptions(request.getStartingOptions().stream()
                    .map(option -> {
                        PackageRequest.FlightRequest flight = option.getFlight();
                        TravelPackage.StartingOption result = new TravelPackage.StartingOption(
                                option.getKey() == null ? java.util.UUID.randomUUID().toString() : option.getKey(),
                                option.getDepartureDate(), option.getCapacity(), option.getPricePerPerson(),
                                flight.getSource().trim(), flight.getOfferId().trim(),
                                flight.getOrigin().trim().toUpperCase(Locale.ROOT),
                                flight.getDestination().trim().toUpperCase(Locale.ROOT),
                                blankToNull(flight.getAirline()), blankToNull(flight.getFlightNumber()),
                                flight.getDepartureAt(), blankToNull(flight.getArrivalAt()),
                                flight.getDurationMinutes(), flight.getStops());
                        result.setReturnFlight(toReturnFlight(option.getReturnFlight()));
                        result.setDoublePriceTotal(option.getDoublePriceTotal());
                        return result;
                    })
                    .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new)));
            if (!request.getStartingOptions().isEmpty()) {
                travelPackage.setPricePerPerson(request.getStartingOptions().stream()
                        .map(PackageRequest.StartingOptionRequest::getPricePerPerson)
                        .min(java.math.BigDecimal::compareTo).orElseThrow());
            }
        }
        travelPackage.setDepartures(request.getDepartures().stream()
                .map(departure -> new TravelPackage.PackageDeparture(
                        departure.getDepartureDate(), request.getStartingOptions() == null
                                || request.getStartingOptions().isEmpty() ? departure.getCapacity()
                                : Math.toIntExact(request.getStartingOptions().stream()
                                        .filter(option -> option.getDepartureDate().equals(departure.getDepartureDate()))
                                        .mapToLong(PackageRequest.StartingOptionRequest::getCapacity).sum())))
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new)));
        travelPackage.setHotels(request.getHotels() == null
                ? new LinkedHashSet<>()
                : java.util.stream.IntStream.range(0, request.getHotels().size())
                        .mapToObj(index -> {
                            PackageRequest.HotelRequest hotel = request.getHotels().get(index);
                            int fallbackOrder = (request.getFlights() == null ? 0 : request.getFlights().size())
                                    + index;
                            return new TravelPackage.PackageHotel(
                                    hotel.getHotelId(),
                                    hotel.getNights(),
                                    hotel.getDisplayOrder() == null
                                            ? fallbackOrder
                                            : hotel.getDisplayOrder(),
                                    hotel.getLatitude(),
                                    hotel.getLongitude(),
                                    hotel.getStartTime(),
                                    blankToNull(hotel.getDescription()),
                                    com.travelplatform.mapper.PackageMapper.joinUrls(hotel.getPhotoUrls()));
                        })
                        .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new)));
        travelPackage.setActivities(request.getActivities() == null
                ? new LinkedHashSet<>()
                : java.util.stream.IntStream.range(0, request.getActivities().size())
                        .mapToObj(index -> {
                            PackageRequest.ActivityRequest activity = request.getActivities().get(index);
                            int flightCount = request.getFlights() == null ? 0 : request.getFlights().size();
                            int hotelCount = request.getHotels() == null ? 0 : request.getHotels().size();
                            int fallbackOrder = flightCount + hotelCount + index;
                            return new TravelPackage.PackageActivity(
                                    activity.getActivityId(),
                                    activity.getDayNumber(),
                                    activity.getDisplayOrder() == null
                                            ? fallbackOrder
                                            : activity.getDisplayOrder(),
                                    activity.getLatitude(),
                                    activity.getLongitude(),
                                    activity.getStartTime(),
                                    blankToNull(activity.getDescription()),
                                    com.travelplatform.mapper.PackageMapper.joinUrls(activity.getPhotoUrls()));
                        })
                        .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new)));
        // one text for each day: a later one for the same day replaces the earlier
        java.util.Map<Short, TravelPackage.PackageDay> days = new java.util.TreeMap<>();
        if (request.getDays() != null) {
            for (PackageRequest.DayRequest day : request.getDays()) {
                if (blankToNull(day.getTitle()) != null || blankToNull(day.getBody()) != null) {
                    days.put(day.getDayNumber(), new TravelPackage.PackageDay(
                            day.getDayNumber(), blankToNull(day.getTitle()), blankToNull(day.getBody())));
                }
            }
        }
        travelPackage.setDays(new LinkedHashSet<>(days.values()));
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }

    private void validateItemOrders(PackageRequest request) {
        List<Integer> itemOrders = new java.util.ArrayList<>();
        boolean hasMissingOrder = false;
        if (request.getFlights() != null) {
            for (PackageRequest.FlightRequest item : request.getFlights()) {
                if (item.getDisplayOrder() == null) {
                    hasMissingOrder = true;
                } else {
                    itemOrders.add(item.getDisplayOrder());
                }
            }
        }
        if (request.getHotels() != null) {
            for (PackageRequest.HotelRequest item : request.getHotels()) {
                if (item.getDisplayOrder() == null) {
                    hasMissingOrder = true;
                } else {
                    itemOrders.add(item.getDisplayOrder());
                }
            }
        }
        if (request.getActivities() != null) {
            for (PackageRequest.ActivityRequest item : request.getActivities()) {
                if (item.getDisplayOrder() == null) {
                    hasMissingOrder = true;
                } else {
                    itemOrders.add(item.getDisplayOrder());
                }
            }
        }
        if (hasMissingOrder && !itemOrders.isEmpty()) {
            throw new BadRequestException("Each package item must have a display order");
        }
        if (itemOrders.stream().anyMatch(order -> order < 0)) {
            throw new BadRequestException("Package item display order cannot be negative");
        }
        if (new HashSet<>(itemOrders).size() != itemOrders.size()) {
            throw new BadRequestException("Package item display orders must be unique");
        }
    }

    private List<PackageResponse> toResponses(List<TravelPackage> packages) {
        if (packages.isEmpty()) {
            return List.of();
        }

        Set<Long> packageIds = packages.stream()
                .map(TravelPackage::getId)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        Map<Long, RatingResponse> ratings = new HashMap<>();
        reviewRepository.aggregatesForPackages(packageIds, ReviewStatus.PUBLISHED)
                .forEach(aggregate -> ratings.put(
                        aggregate.getTargetId(), ReviewService.toRating(aggregate)));

        Map<Long, Activity> activities = activityDetails(packages);
        RatingResponse noRating = ReviewService.toRating(null);
        List<PackageResponse> responses = packages.stream()
                .map(travelPackage -> packageMapper.toResponse(
                        travelPackage,
                        Map.of(),
                        activities,
                        ratings.getOrDefault(travelPackage.getId(), noRating)))
                .toList();
        responses.forEach(response -> packageCapacityService.addRemainingSeats(response.getId(), response.getDepartures()));
        packageCapacityService.addStartingOptionSeats(responses);
        return responses;
    }

    private Map<Long, Activity> activityDetails(List<TravelPackage> packages) {
        Set<Long> activityIds = new LinkedHashSet<>();
        for (TravelPackage travelPackage : packages) {
            if (travelPackage.getActivities() != null) {
                travelPackage.getActivities().stream()
                        .map(TravelPackage.PackageActivity::getActivityId)
                        .forEach(activityIds::add);
            }
        }
        if (activityIds.isEmpty()) {
            return Map.of();
        }

        Map<Long, Activity> details = new HashMap<>();
        activityRepository.findAllById(activityIds)
                .forEach(activity -> details.put(activity.getId(), activity));
        return details;
    }

    private void validateReferences(PackageRequest request) {
        if (request.getHotels() != null) {
            Set<Long> hotelIds = new HashSet<>();
            for (PackageRequest.HotelRequest hotel : request.getHotels()) {
                if (!hotelIds.add(hotel.getHotelId())) {
                    throw new BadRequestException("A hotel can only be added once to a package");
                }
                if (!catalogEntryExists("hotels", hotel.getHotelId())) {
                    throw new ResourceNotFoundException("Hotel not found with id: " + hotel.getHotelId());
                }
            }
        }

        if (request.getActivities() != null) {
            Set<Long> activityIds = new HashSet<>();
            for (PackageRequest.ActivityRequest activity : request.getActivities()) {
                if (!activityIds.add(activity.getActivityId())) {
                    throw new BadRequestException("An activity can only be added once to a package");
                }
                if (activity.getDayNumber() > request.getDurationDays()) {
                    throw new BadRequestException("Activity day number cannot exceed package duration");
                }
                if (!catalogEntryExists("activities", activity.getActivityId())) {
                    throw new ResourceNotFoundException("Activity not found with id: " + activity.getActivityId());
                }
            }
        }
    }

    private void validateFlights(PackageRequest request) {
        if (request.getFlights() == null) {
            return;
        }
        for (PackageRequest.FlightRequest flight : request.getFlights()) {
            if (flight == null) {
                throw new BadRequestException("A package flight cannot be empty");
            }
            if (flight.getFlightId() != null && flight.getFlightId() < 1) {
                throw new BadRequestException("Flight ID must be positive");
            }
            boolean hasDetails = hasText(flight.getOrigin())
                    || hasText(flight.getDestination())
                    || hasText(flight.getAirline());
            if (flight.getFlightId() == null && !hasDetails) {
                throw new BadRequestException("A package flight needs an ID or flight details");
            }
        }
    }

    private void validateStartingOptions(PackageRequest request, TravelPackage existing) {
        List<PackageRequest.StartingOptionRequest> options = request.getStartingOptions();
        if (options == null) {
            if (existing != null && !existing.getStartingOptions().isEmpty()) {
                throw new BadRequestException("Starting options must be included when updating this package");
            }
            return;
        }
        Map<String, TravelPackage.StartingOption> old = existing == null ? Map.of()
                : existing.getStartingOptions().stream().collect(java.util.stream.Collectors.toMap(
                        TravelPackage.StartingOption::getKey, option -> option));
        if (existing != null && old.isEmpty() && !options.isEmpty()
                && bookingRepository.existsByPackageIdAndStartingOptionKeyIsNullAndServiceStartDateAfter(
                        existing.getId(), today())) {
            throw new BadRequestException("Starting options cannot be enabled on a package with future legacy bookings");
        }
        if (existing != null && !old.isEmpty() && options.isEmpty()
                && bookingRepository.existsByPackageIdAndStartingOptionKeyIsNotNullAndServiceStartDateAfter(
                        existing.getId(), today())) {
            throw new BadRequestException("Starting options cannot be removed from a package with future bookings");
        }
        Set<String> keys = new HashSet<>();
        Set<String> airportDates = new HashSet<>();
        Set<LocalDate> dates = request.getDepartures().stream()
                .map(PackageRequest.DepartureRequest::getDepartureDate).collect(java.util.stream.Collectors.toSet());
        for (PackageRequest.StartingOptionRequest option : options) {
            if (option == null || option.getFlight() == null || option.getDepartureDate() == null
                    || option.getCapacity() == null || option.getCapacity() < 1
                    || option.getPricePerPerson() == null || option.getPricePerPerson().signum() <= 0) {
                throw new BadRequestException("Each starting option needs a date, price, capacity and flight");
            }
            PackageRequest.FlightRequest flight = option.getFlight();
            PackageRequest.FlightRequest returnFlight = option.getReturnFlight();
            if (!dates.contains(option.getDepartureDate())
                    || !hasText(flight.getSource()) || !hasText(flight.getOfferId())
                    || AirportCountries.countryOf(flight.getOrigin()).isEmpty()
                    || AirportCountries.countryOf(flight.getDestination()).isEmpty()
                    || !hasText(flight.getDepartureAt())
                    || !flight.getDepartureAt().startsWith(option.getDepartureDate().toString() + "T")) {
                throw new BadRequestException(
                        "Each starting option needs a selected flight on its departure date with known airports");
            }
            try {
                java.time.LocalDateTime.parse(flight.getDepartureAt());
            } catch (java.time.format.DateTimeParseException ex) {
                throw new BadRequestException("Starting flight departure time must be a valid local date and time");
            }
            if (existing == null && returnFlight == null) {
                throw new BadRequestException("Each new starting option needs a return flight");
            }
            if (returnFlight != null) {
                LocalDate returnDate = option.getDepartureDate().plusDays(request.getDurationDays() - 1L);
                if (!hasText(returnFlight.getSource()) || !hasText(returnFlight.getOfferId())
                        || AirportCountries.countryOf(returnFlight.getOrigin()).isEmpty()
                        || !hasText(returnFlight.getDestination())
                        || !returnFlight.getDestination().trim().equalsIgnoreCase(flight.getOrigin().trim())
                        || !hasText(returnFlight.getDepartureAt())
                        || !returnFlight.getDepartureAt().startsWith(returnDate + "T")) {
                    throw new BadRequestException("The return flight must arrive at the starting airport and depart on the last day");
                }
                try {
                    java.time.LocalDateTime.parse(returnFlight.getDepartureAt());
                } catch (java.time.format.DateTimeParseException ex) {
                    throw new BadRequestException("Return flight departure time must be a valid local date and time");
                }
            }
            String routeKey = flight.getOrigin().trim().toUpperCase(Locale.ROOT) + ":" + option.getDepartureDate();
            if (!airportDates.add(routeKey)) {
                throw new BadRequestException("A starting airport can only have one option per date");
            }
            if (option.getKey() != null && (!keys.add(option.getKey()) || !old.containsKey(option.getKey()))) {
                throw new BadRequestException("Invalid starting option key");
            }
            if (option.getKey() != null && bookingRepository
                    .existsByPackageIdAndStartingOptionKeyAndServiceStartDateAfter(existing.getId(), option.getKey(), today())) {
                TravelPackage.StartingOption previous = old.get(option.getKey());
                if (!previous.getDepartureDate().equals(option.getDepartureDate())
                        || !previous.getOrigin().equalsIgnoreCase(flight.getOrigin().trim())
                        || !previous.getDestination().equalsIgnoreCase(flight.getDestination().trim())
                        || !previous.getOfferId().equals(flight.getOfferId().trim())
                        || !previous.getSource().equals(flight.getSource().trim())
                        || !previous.getDepartureAt().equals(flight.getDepartureAt())
                        || !java.util.Objects.equals(previous.getAirline(), blankToNull(flight.getAirline()))
                        || !java.util.Objects.equals(previous.getFlightNumber(), blankToNull(flight.getFlightNumber()))
                        || !java.util.Objects.equals(previous.getArrivalAt(), blankToNull(flight.getArrivalAt()))
                        || !java.util.Objects.equals(previous.getDurationMinutes(), flight.getDurationMinutes())
                        || !java.util.Objects.equals(previous.getStops(), flight.getStops())
                        || !java.util.Objects.equals(previous.getReturnFlight(), toReturnFlight(returnFlight))) {
                    throw new BadRequestException("A booked starting flight cannot be changed");
                }
            }
        }
        for (String key : old.keySet()) {
            if (!keys.contains(key) && bookingRepository.existsByPackageIdAndStartingOptionKeyAndServiceStartDateAfter(
                    existing.getId(), key, today())) {
                throw new BadRequestException("A booked starting option cannot be removed");
            }
        }
        if (!options.isEmpty() && !options.stream().map(PackageRequest.StartingOptionRequest::getDepartureDate)
                .collect(java.util.stream.Collectors.toSet()).equals(dates)) {
            throw new BadRequestException("Each departure date needs at least one starting option");
        }
        for (LocalDate date : dates) {
            long total = options.stream().filter(option -> option.getDepartureDate().equals(date))
                    .mapToLong(PackageRequest.StartingOptionRequest::getCapacity).sum();
            if (total > Integer.MAX_VALUE) {
                throw new BadRequestException("Total starting option capacity is too large on " + date);
            }
        }
    }

    private TravelPackage.ReturnFlight toReturnFlight(PackageRequest.FlightRequest flight) {
        if (flight == null) return null;
        return new TravelPackage.ReturnFlight(flight.getSource().trim(), flight.getOfferId().trim(),
                flight.getOrigin().trim().toUpperCase(Locale.ROOT),
                flight.getDestination().trim().toUpperCase(Locale.ROOT),
                blankToNull(flight.getAirline()), blankToNull(flight.getFlightNumber()),
                flight.getDepartureAt(), blankToNull(flight.getArrivalAt()),
                flight.getDurationMinutes(), flight.getStops());
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private void validateCurrency(PackageRequest request) {
        if (!systemCurrency.equals(request.getCurrency())) {
            throw new BadRequestException("Package currency must be " + systemCurrency);
        }
    }

    private boolean catalogEntryExists(String tableName, Long id) {
        String query = "SELECT COUNT(*) FROM " + tableName + " WHERE id = ?";
        Integer count = jdbcTemplate.queryForObject(query, Integer.class, id);
        return count != null && count > 0;
    }

    private String normalizeFilter(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private boolean containsIgnoreCase(String value, String normalizedPart) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(normalizedPart);
    }
}
