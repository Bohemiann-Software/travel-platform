package com.travelplatform.service;

import com.travelplatform.dto.request.UpdateProfileRequest;
import com.travelplatform.dto.response.UserResponse;
import com.travelplatform.entity.User;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.mapper.UserMapper;
import com.travelplatform.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Service class handling user querying and profile management.
 * Enforces business boundaries and transactions.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final CurrentUserProvider currentUserProvider;

    public UserResponse getCurrentUserProfile() {
        return userMapper.toSelfResponse(loadCurrentUser());
    }

    @Transactional
    public UserResponse updateCurrentUserProfile(UpdateProfileRequest request) {
        User user = loadCurrentUser();
        user.setFirstName(request.getFirstName().trim());
        user.setLastName(request.getLastName().trim());
        user.setPhoneNumber(normalizeOptional(request.getPhoneNumber()));
        user.setIdentityNumber(normalizeOptional(request.getIdentityNumber()));
        user.setAddress(normalizeOptional(request.getAddress()));
        user.setCity(normalizeOptional(request.getCity()));
        user.setCountry(normalizeOptional(request.getCountry()));

        User saved = userRepository.saveAndFlush(user);
        return userMapper.toSelfResponse(saved);
    }

    /** Ensures all iyzico Checkout Form buyer/billing fields are filled before payment initialization. */
    public void requireCompletePaymentProfile(User user) {
        if (user == null || !user.hasCompletePaymentProfile()) {
            throw new BadRequestException(
                    "Please complete your phone number, identity number, address, city, and country before paying.");
        }
    }

    public UserResponse getUserById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
        return userMapper.toResponse(user);
    }

    public UserResponse getUserByEmail(String email) {
        String normalizedEmail = email != null ? email.trim().toLowerCase(Locale.ROOT) : null;
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));
        return userMapper.toResponse(user);
    }

    public List<UserResponse> getAllUsers() {
        return userRepository.findAll().stream()
                .map(userMapper::toResponse)
                .collect(Collectors.toList());
    }

    private User loadCurrentUser() {
        Long userId = currentUserProvider.currentUserId();
        return userRepository.findById(userId)
                .orElseThrow(() -> new AuthenticationCredentialsNotFoundException("Authenticated user not found"));
    }

    private static String normalizeOptional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
