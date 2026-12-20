package com.travelplatform.service;

import com.travelplatform.config.BookingProperties;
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
                .orElseThrow(() -> new ResourceNotFoundException("Package not found with id: " + id));
        if (!hasUpcomingDeparture(travelPackage, today())) {
            throw new ResourceNotFoundException("Package not found with id: " + id);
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
        return response;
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
        TravelPackage travelPackage = getActiveEntity(id);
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

    private void replaceReferences(TravelPackage travelPackage, PackageRequest request) {
        travelPackage.setDepartures(request.getDepartures().stream()
                .map(departure -> new TravelPackage.PackageDeparture(
                        departure.getDepartureDate(), departure.getCapacity()))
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
        return packages.stream()
                .map(travelPackage -> packageMapper.toResponse(
                        travelPackage,
                        Map.of(),
                        activities,
                        ratings.getOrDefault(travelPackage.getId(), noRating)))
                .toList();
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
