package com.travelplatform.service;

import com.travelplatform.config.JwtUtils;
import com.travelplatform.dto.request.LoginRequest;
import com.travelplatform.dto.request.RegisterRequest;
import com.travelplatform.dto.response.AuthResponse;
import com.travelplatform.dto.response.UserResponse;
import com.travelplatform.entity.Role;
import com.travelplatform.entity.RoleType;
import com.travelplatform.entity.User;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.mapper.UserMapper;
import com.travelplatform.repository.RoleRepository;
import com.travelplatform.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Collections;
import java.util.HashSet;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtUtils jwtUtils;

    @Mock
    private UserMapper userMapper;

    @Mock
    private CurrentUserProvider currentUserProvider;

    @InjectMocks
    private AuthService authService;

    @Test
    @DisplayName("register normalizes email (trimmed and lowercased) for exists check and user persistence")
    void register_normalizesEmail() {
        RegisterRequest request = RegisterRequest.builder()
                .email("  Test.User@Example.COM  ")
                .password("Password123!")
                .firstName("Test")
                .lastName("User")
                .build();

        Role role = Role.builder().name(RoleType.ROLE_USER).build();
        when(userRepository.existsByEmail("test.user@example.com")).thenReturn(false);
        when(roleRepository.findByName(RoleType.ROLE_USER)).thenReturn(Optional.of(role));
        when(passwordEncoder.encode("Password123!")).thenReturn("encodedPassword");

        User savedUser = User.builder()
                .email("test.user@example.com")
                .passwordHash("encodedPassword")
                .firstName("Test")
                .lastName("User")
                .active(true)
                .roles(new HashSet<>(Collections.singletonList(role)))
                .build();
        when(userRepository.save(any(User.class))).thenReturn(savedUser);
        when(jwtUtils.generateToken(any(), any())).thenReturn("mockToken");
        when(userMapper.toSelfResponse(any(User.class))).thenReturn(UserResponse.builder().email("test.user@example.com").build());

        AuthResponse response = authService.register(request);

        assertThat(response).isNotNull();
        verify(userRepository).existsByEmail("test.user@example.com");

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertThat(userCaptor.getValue().getEmail()).isEqualTo("test.user@example.com");
    }

    @Test
    @DisplayName("register throws BadRequestException when normalized email exists")
    void register_throwsException_whenNormalizedEmailExists() {
        RegisterRequest request = RegisterRequest.builder()
                .email("  EXISTING@example.com ")
                .password("Password123!")
                .firstName("Existing")
                .lastName("User")
                .build();

        when(userRepository.existsByEmail("existing@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("An account with this email already exists: existing@example.com");

        verify(userRepository).existsByEmail("existing@example.com");
    }

    @Test
    @DisplayName("login normalizes email before querying user repository")
    void login_normalizesEmail() {
        LoginRequest request = LoginRequest.builder()
                .email("  User@Example.COM  ")
                .password("Password123!")
                .build();

        User user = User.builder()
                .email("user@example.com")
                .passwordHash("encodedPassword")
                .active(true)
                .roles(new HashSet<>())
                .build();

        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Password123!", "encodedPassword")).thenReturn(true);
        when(jwtUtils.generateToken(any(), any())).thenReturn("mockToken");
        when(userMapper.toSelfResponse(any(User.class))).thenReturn(UserResponse.builder().email("user@example.com").build());

        AuthResponse response = authService.login(request);

        assertThat(response).isNotNull();
        verify(userRepository).findByEmail("user@example.com");
    }

    @Test
    @DisplayName("getCurrentUser returns mapped UserResponse for currentUserProvider user")
    void getCurrentUser_returnsMappedUser() {
        User user = User.builder()
                .email("me@example.com")
                .firstName("Me")
                .lastName("User")
                .active(true)
                .roles(new HashSet<>())
                .build();
        user.setId(42L);
        UserResponse expected = UserResponse.builder().id(42L).email("me@example.com").build();

        when(currentUserProvider.currentUserId()).thenReturn(42L);
        when(userRepository.findById(42L)).thenReturn(Optional.of(user));
        when(userMapper.toSelfResponse(user)).thenReturn(expected);

        UserResponse actual = authService.getCurrentUser();

        assertThat(actual).isSameAs(expected);
        verify(currentUserProvider).currentUserId();
        verify(userRepository).findById(42L);
    }

    @Test
    @DisplayName("getCurrentUser throws AuthenticationCredentialsNotFoundException when user is missing")
    void getCurrentUser_missingUser_throws() {
        when(currentUserProvider.currentUserId()).thenReturn(99L);
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.getCurrentUser())
                .isInstanceOf(AuthenticationCredentialsNotFoundException.class);
    }
}

