package com.travelplatform.service;

import com.travelplatform.config.BookingProperties;
import com.travelplatform.entity.User;
import com.travelplatform.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.annotation.Profile;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DevStubCurrentUserProviderTest {

    @Mock
    private UserRepository userRepository;

    @Test
    @DisplayName("the stub is active only in the dev and test profiles, so the app fails to start in prod without a real provider")
    void classIsOnlyActiveInDevAndTest() {
        Profile profile = DevStubCurrentUserProvider.class.getAnnotation(Profile.class);

        assertThat(profile).isNotNull();
        assertThat(profile.value()).containsExactlyInAnyOrder("dev", "test");
    }

    @Test
    @DisplayName("currentUserId returns the id of the stub user found by the configured email")
    void currentUserId_returnsIdOfStubUser() {
        BookingProperties properties = new BookingProperties();
        User stub = User.builder().email(properties.getDevStubUserEmail()).build();
        stub.setId(42L);
        when(userRepository.findByEmail("dev-stub@travelplatform.local")).thenReturn(Optional.of(stub));

        Long id = new DevStubCurrentUserProvider(userRepository, properties).currentUserId();

        assertThat(id).isEqualTo(42L);
    }

    @Test
    @DisplayName("currentUserId throws IllegalStateException when the stub user does not exist")
    void currentUserId_missingUser_throwsIllegalState() {
        when(userRepository.findByEmail("dev-stub@travelplatform.local")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> new DevStubCurrentUserProvider(userRepository, new BookingProperties())
                .currentUserId())
                .isInstanceOf(IllegalStateException.class);
    }
}
