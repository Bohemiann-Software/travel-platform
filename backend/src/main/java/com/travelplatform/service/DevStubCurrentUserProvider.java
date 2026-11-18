package com.travelplatform.service;

import com.travelplatform.config.BookingProperties;
import com.travelplatform.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/**
 * Development stand-in for the real "who is the caller" lookup: always returns the stub user.
 * Only active in the dev and test profiles. In prod there is no CurrentUserProvider bean, so the
 * app refuses to start until the JWT-based implementation exists, instead of silently running
 * every request as one user.
 */
@Service
@Profile({"dev", "test"})
@RequiredArgsConstructor
public class DevStubCurrentUserProvider implements CurrentUserProvider {

    private final UserRepository userRepository;
    private final BookingProperties bookingProperties;

    @Override
    public Long currentUserId() {
        String email = bookingProperties.getDevStubUserEmail();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("Dev stub user not found: " + email))
                .getId();
    }
}
