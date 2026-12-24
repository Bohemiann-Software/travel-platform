package com.travelplatform.service;

import com.travelplatform.dto.request.UpdatePreferencesRequest;
import com.travelplatform.dto.response.AirportResponse;
import com.travelplatform.dto.response.UserPreferenceResponse;
import com.travelplatform.entity.Amenity;
import com.travelplatform.entity.UserPreference;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.mapper.UserPreferenceMapper;
import com.travelplatform.repository.AmenityRepository;
import com.travelplatform.repository.HotelRepository;
import com.travelplatform.repository.TravelPackageRepository;
import com.travelplatform.repository.UserPreferenceRepository;
import com.travelplatform.service.recommendation.Recommender;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class UserPreferenceService {
    private final CurrentUserProvider currentUser;
    private final UserPreferenceRepository preferences;
    private final AmenityRepository amenities;
    private final AirportCatalog airports;
    private final HotelRepository hotels;
    private final TravelPackageRepository packages;
    private final UserPreferenceMapper mapper;
    private final Clock clock;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public UserPreferenceResponse getMyPreferences() {
        return mapper.toResponse(loadOrEmpty(currentUser.currentUserId()));
    }

    /** The cities a recommendation can match: those with an airport, a stored hotel or an active package. */
    @Transactional(readOnly = true)
    public List<String> cities() {
        return knownCities().values().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    /** City names by the key the recommender compares, so "izmir" is the known city "İzmir". */
    private Map<String, String> knownCities() {
        Map<String, String> known = new HashMap<>();
        Stream.of(airports.search("", Integer.MAX_VALUE).stream().map(AirportResponse::city),
                        packages.findActiveDestinations().stream(), hotels.findCities().stream())
                .flatMap(names -> names)
                .filter(name -> Recommender.cityKey(name) != null)
                .forEach(name -> known.putIfAbsent(Recommender.cityKey(name), name.split(",", 2)[0].strip()));
        return known;
    }

    @Transactional
    public UserPreferenceResponse replaceMyPreferences(UpdatePreferencesRequest request) {
        Long userId = preferences.lockActiveUser(currentUser.currentUserId())
                .orElseThrow(() -> new AuthenticationCredentialsNotFoundException("Active user required"));
        Set<String> codes = choices(request.preferredAmenities());
        Set<Amenity> selected = codes.isEmpty() ? Set.of() : Set.copyOf(amenities.findByCodeIn(codes));
        if (selected.size() != codes.size()) {
            throw new BadRequestException("One or more preferred amenity codes are unknown");
        }
        Set<String> cities = choices(request.preferredCities());
        Set<String> known = cities.isEmpty() ? Set.of() : knownCities().keySet();
        String unknown = cities.stream().filter(city -> !known.contains(Recommender.cityKey(city)))
                .sorted().collect(Collectors.joining(", "));
        if (!unknown.isEmpty()) {
            throw new BadRequestException("Unknown city: " + unknown + ". Remove it, or choose one from the suggestions");
        }

        UserPreference preference = loadOrEmpty(userId);
        Short budget = request.budgetLevel() == null ? null : request.budgetLevel().shortValueExact();
        preference.replace(budget, request.travelStyle(), cities, selected, clock.instant());
        return mapper.toResponse(preferences.saveAndFlush(preference));
    }

    private UserPreference loadOrEmpty(Long userId) {
        return preferences.findById(userId).orElseGet(() -> new UserPreference(userId));
    }

    private static Set<String> choices(List<String> values) {
        if (values == null) {
            return Set.of();
        }
        return values.stream().map(String::strip).collect(Collectors.toSet());
    }
}
