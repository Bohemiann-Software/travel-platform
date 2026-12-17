package com.travelplatform.service;

import com.travelplatform.dto.request.UpdatePreferencesRequest;
import com.travelplatform.dto.response.UserPreferenceResponse;
import com.travelplatform.entity.Amenity;
import com.travelplatform.entity.UserPreference;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.mapper.UserPreferenceMapper;
import com.travelplatform.repository.AmenityRepository;
import com.travelplatform.repository.UserPreferenceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserPreferenceService {
    private final CurrentUserProvider currentUser;
    private final UserPreferenceRepository preferences;
    private final AmenityRepository amenities;
    private final UserPreferenceMapper mapper;
    private final Clock clock;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public UserPreferenceResponse getMyPreferences() {
        return mapper.toResponse(loadOrEmpty(currentUser.currentUserId()));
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

        UserPreference preference = loadOrEmpty(userId);
        Short budget = request.budgetLevel() == null ? null : request.budgetLevel().shortValueExact();
        preference.replace(budget, request.travelStyle(), choices(request.preferredCities()), selected, clock.instant());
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
