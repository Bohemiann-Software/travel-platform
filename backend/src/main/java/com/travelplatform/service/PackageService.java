package com.travelplatform.service;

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

    @Value("${app.currency:EUR}")
    private String systemCurrency = "EUR";

    public List<PackageResponse> search(String destination, String keyword) {
        String normalizedDestination = normalizeFilter(destination);
        String normalizedKeyword = normalizeFilter(keyword);

        List<TravelPackage> packages = travelPackageRepository.findByActiveTrueOrderByTitleAsc().stream()
                .filter(travelPackage -> normalizedDestination == null
                        || containsIgnoreCase(travelPackage.getDestination(), normalizedDestination))
                .filter(travelPackage -> normalizedKeyword == null
                        || containsIgnoreCase(travelPackage.getTitle(), normalizedKeyword)
                        || containsIgnoreCase(travelPackage.getDescription(), normalizedKeyword)
                        || containsIgnoreCase(travelPackage.getDestination(), normalizedKeyword))
                .toList();
        return toResponses(packages);
    }

    public PackageResponse getById(Long id) {
        TravelPackage travelPackage = travelPackageRepository.findByIdAndActiveTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException("Package not found with id: " + id));
        Map<Long, HotelSummaryResponse> hotelDetails = new LinkedHashMap<>();
        if (travelPackage.getHotels() != null) {
            for (TravelPackage.PackageHotel hotel : travelPackage.getHotels()) {
                hotelDetails.put(hotel.getHotelId(), hotelService.getStoredHotel(hotel.getHotelId()));
            }
        }
        Map<Long, Activity> activityDetails = activityDetails(List.of(travelPackage));
        RatingResponse ourRating = ReviewService.toRating(
                reviewRepository.aggregateForPackage(id, ReviewStatus.PUBLISHED));
        return packageMapper.toResponse(travelPackage, hotelDetails, activityDetails, ourRating);
    }

    @Transactional
    public PackageResponse create(PackageRequest request) {
        validateCurrency(request);
        validateReferences(request);
        TravelPackage travelPackage = packageMapper.toEntity(request);
        replaceReferences(travelPackage, request);
        TravelPackage saved = travelPackageRepository.save(travelPackage);
        return getById(saved.getId());
    }

    @Transactional
    public PackageResponse update(Long id, PackageRequest request) {
        validateCurrency(request);
        validateReferences(request);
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
        travelPackage.setHotels(request.getHotels() == null
                ? new LinkedHashSet<>()
                : request.getHotels().stream()
                        .map(hotel -> new TravelPackage.PackageHotel(hotel.getHotelId(), hotel.getNights()))
                        .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new)));
        travelPackage.setActivities(request.getActivities() == null
                ? new LinkedHashSet<>()
                : request.getActivities().stream()
                        .map(activity -> new TravelPackage.PackageActivity(
                                activity.getActivityId(), activity.getDayNumber()))
                        .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new)));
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
