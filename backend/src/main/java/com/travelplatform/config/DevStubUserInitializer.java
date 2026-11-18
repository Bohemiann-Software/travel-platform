package com.travelplatform.config;

import com.travelplatform.entity.User;
import com.travelplatform.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Creates the development stub user at startup if it does not exist yet.
 * The password hash "!" is not a valid BCrypt hash, so nobody can log in as this user.
 */
@Component
@Profile({"dev", "test"})
@RequiredArgsConstructor
public class DevStubUserInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final BookingProperties bookingProperties;

    @Override
    public void run(String... args) {
        String email = bookingProperties.getDevStubUserEmail();
        if (userRepository.existsByEmail(email)) {
            return;
        }
        userRepository.save(User.builder()
                .email(email)
                .passwordHash("!")
                .firstName("Dev")
                .lastName("Stub")
                .build());
    }
}
