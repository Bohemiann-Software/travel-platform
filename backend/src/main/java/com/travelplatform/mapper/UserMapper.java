package com.travelplatform.mapper;

import com.travelplatform.dto.response.UserResponse;
import com.travelplatform.entity.Role;
import com.travelplatform.entity.User;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.stream.Collectors;

/**
 * Mapper component converting between User entity and UserResponse DTO.
 */
@Component
public class UserMapper {

    public UserResponse toResponse(User user) {
        if (user == null) {
            return null;
        }

        return baseBuilder(user).build();
    }

    /** Includes private buyer/billing fields; only for the authenticated user's own session/profile endpoints. */
    public UserResponse toSelfResponse(User user) {
        if (user == null) {
            return null;
        }

        return baseBuilder(user)
                .identityNumber(user.getIdentityNumber())
                .address(user.getAddress())
                .city(user.getCity())
                .country(user.getCountry())
                .paymentProfileComplete(user.hasCompletePaymentProfile())
                .build();
    }

    private UserResponse.UserResponseBuilder baseBuilder(User user) {
        return UserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .phoneNumber(user.getPhoneNumber())
                .active(user.isActive())
                .roles(user.getRoles() != null
                        ? user.getRoles().stream()
                            .map(Role::getName)
                            .map(Enum::name)
                            .collect(Collectors.toSet())
                        : Collections.emptySet())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt());
    }
}
