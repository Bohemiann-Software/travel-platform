package com.travelplatform.service;

import com.travelplatform.dto.request.UpdateProfileRequest;
import com.travelplatform.dto.response.UserResponse;
import com.travelplatform.entity.User;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.mapper.UserMapper;
import com.travelplatform.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserMapper userMapper;

    @Mock
    private CurrentUserProvider currentUserProvider;

    @InjectMocks
    private UserService userService;

    private User user;
    private UserResponse userResponse;

    @BeforeEach
    void setUp() {
        user = User.builder()
                .email("murat@travelplatform.com")
                .firstName("Murat")
                .lastName("Toprak")
                .active(true)
                .build();
        user.setId(1L);

        userResponse = UserResponse.builder()
                .id(1L)
                .email("murat@travelplatform.com")
                .firstName("Murat")
                .lastName("Toprak")
                .active(true)
                .build();
    }

    @Test
    @DisplayName("getUserById returns UserResponse when user exists")
    void getUserById_Success() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(userMapper.toResponse(user)).thenReturn(userResponse);

        UserResponse result = userService.getUserById(1L);

        assertThat(result).isNotNull();
        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getEmail()).isEqualTo("murat@travelplatform.com");
        verify(userRepository).findById(1L);
    }

    @Test
    @DisplayName("getUserById throws ResourceNotFoundException when user does not exist")
    void getUserById_NotFound() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getUserById(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("User not found with id: 99");
    }

    @Test
    @DisplayName("getCurrentUserProfile returns self profile for authenticated user")
    void getCurrentUserProfile_Success() {
        UserResponse selfResponse = UserResponse.builder()
                .id(1L)
                .email("murat@travelplatform.com")
                .firstName("Murat")
                .lastName("Toprak")
                .paymentProfileComplete(false)
                .build();
        when(currentUserProvider.currentUserId()).thenReturn(1L);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(userMapper.toSelfResponse(user)).thenReturn(selfResponse);

        UserResponse result = userService.getCurrentUserProfile();

        assertThat(result).isSameAs(selfResponse);
        verify(userMapper).toSelfResponse(user);
    }

    @Test
    @DisplayName("updateCurrentUserProfile trims fields, allows partial saves, and normalizes blanks to null")
    void updateCurrentUserProfile_Success() {
        UpdateProfileRequest request = UpdateProfileRequest.builder()
                .firstName("  Murat ")
                .lastName(" Toprak  ")
                .phoneNumber(" +905551234567 ")
                .identityNumber("   ")
                .address(" Bagdat Cad. No:1 ")
                .city("Istanbul")
                .country("")
                .build();

        when(currentUserProvider.currentUserId()).thenReturn(1L);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userMapper.toSelfResponse(user)).thenReturn(userResponse);

        userService.updateCurrentUserProfile(request);

        assertThat(user.getFirstName()).isEqualTo("Murat");
        assertThat(user.getLastName()).isEqualTo("Toprak");
        assertThat(user.getPhoneNumber()).isEqualTo("+905551234567");
        assertThat(user.getIdentityNumber()).isNull();
        assertThat(user.getAddress()).isEqualTo("Bagdat Cad. No:1");
        assertThat(user.getCity()).isEqualTo("Istanbul");
        assertThat(user.getCountry()).isNull();
        assertThat(user.hasCompletePaymentProfile()).isFalse();
        verify(userRepository).saveAndFlush(user);
    }

    @Test
    @DisplayName("requireCompletePaymentProfile throws BadRequestException when any buyer field is missing")
    void requireCompletePaymentProfile_IncompleteThrows() {
        user.setPhoneNumber("+905551234567");
        user.setIdentityNumber("11111111111");
        user.setAddress("Street 1");
        user.setCity("Istanbul");
        user.setCountry(null);

        assertThatThrownBy(() -> userService.requireCompletePaymentProfile(user))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("phone number, identity number, address, city, and country");

        user.setCountry("Turkey");
        assertThatCode(() -> userService.requireCompletePaymentProfile(user)).doesNotThrowAnyException();
    }
}
