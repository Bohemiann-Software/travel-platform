package com.travelplatform.service;

import com.travelplatform.config.JwtUtils;
import com.travelplatform.config.PasswordResetProperties;
import com.travelplatform.dto.request.ForgotPasswordRequest;
import com.travelplatform.dto.request.LoginRequest;
import com.travelplatform.dto.request.RegisterRequest;
import com.travelplatform.dto.request.ResetPasswordRequest;
import com.travelplatform.dto.response.AuthResponse;
import com.travelplatform.dto.response.UserResponse;
import com.travelplatform.entity.PasswordResetToken;
import com.travelplatform.entity.Role;
import com.travelplatform.entity.RoleType;
import com.travelplatform.entity.User;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.mapper.UserMapper;
import com.travelplatform.repository.PasswordResetTokenRepository;
import com.travelplatform.repository.RoleRepository;
import com.travelplatform.repository.UserRepository;
import com.travelplatform.service.email.EmailService;
import com.travelplatform.service.email.PasswordResetEmailData;
import com.travelplatform.service.email.RegistrationEmailData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.HashSet;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtUtils jwtUtils;

    @Mock
    private UserMapper userMapper;

    @Mock
    private CurrentUserProvider currentUserProvider;

    @Mock
    private EmailService emailService;

    @Spy
    private PasswordResetProperties passwordResetProperties = new PasswordResetProperties();

    @Spy
    private Clock clock = Clock.fixed(Instant.parse("2026-12-16T18:00:00Z"), ZoneOffset.UTC);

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
        savedUser.setId(11L);
        when(userRepository.save(any(User.class))).thenReturn(savedUser);
        when(jwtUtils.generateToken(any(), any())).thenReturn("mockToken");
        when(userMapper.toSelfResponse(any(User.class))).thenReturn(UserResponse.builder().email("test.user@example.com").build());

        AuthResponse response = authService.register(request);

        assertThat(response).isNotNull();
        verify(userRepository).existsByEmail("test.user@example.com");

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertThat(userCaptor.getValue().getEmail()).isEqualTo("test.user@example.com");

        ArgumentCaptor<RegistrationEmailData> emailCaptor = ArgumentCaptor.forClass(RegistrationEmailData.class);
        verify(emailService).sendRegistration(emailCaptor.capture());
        assertThat(emailCaptor.getValue().userId()).isEqualTo(11L);
        assertThat(emailCaptor.getValue().recipientEmail().value()).isEqualTo("test.user@example.com");
        assertThat(emailCaptor.getValue().firstName()).isEqualTo("Test");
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
        verifyNoInteractions(emailService);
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

    @Test
    @DisplayName("requestPasswordReset ignores unknown email without sending mail")
    void requestPasswordReset_unknownEmail_doesNothing() {
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        authService.requestPasswordReset(new ForgotPasswordRequest("  Missing@Example.com "));

        verifyNoInteractions(passwordResetTokenRepository, emailService);
    }

    @Test
    @DisplayName("requestPasswordReset ignores deactivated user without sending mail")
    void requestPasswordReset_inactiveUser_doesNothing() {
        User inactive = User.builder().email("ada@example.com").active(false).build();
        inactive.setId(5L);
        when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(inactive));

        authService.requestPasswordReset(new ForgotPasswordRequest("ada@example.com"));

        verifyNoInteractions(passwordResetTokenRepository, emailService);
    }

    @Test
    @DisplayName("requestPasswordReset hashes token, invalidates old tokens, and schedules PASSWORD_RESET email")
    void requestPasswordReset_activeUser_createsHashedTokenAndSendsEmail() {
        User user = User.builder()
                .email("ada@example.com")
                .firstName("Ada")
                .lastName("Lovelace")
                .active(true)
                .build();
        user.setId(7L);
        when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(user));

        authService.requestPasswordReset(new ForgotPasswordRequest("  ADA@Example.com  "));

        Instant now = clock.instant();
        Instant expectedExpiry = now.plus(30, ChronoUnit.MINUTES);
        verify(passwordResetTokenRepository).invalidateUnusedForUser(7L, now);

        ArgumentCaptor<PasswordResetToken> tokenCaptor = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(passwordResetTokenRepository).save(tokenCaptor.capture());

        ArgumentCaptor<PasswordResetEmailData> dataCaptor = ArgumentCaptor.forClass(PasswordResetEmailData.class);
        ArgumentCaptor<String> rawTokenCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendPasswordReset(dataCaptor.capture(), rawTokenCaptor.capture());

        String rawToken = rawTokenCaptor.getValue();
        PasswordResetToken saved = tokenCaptor.getValue();
        assertThat(rawToken).isNotBlank();
        assertThat(saved.getTokenHash()).isEqualTo(AuthService.sha256Hex(rawToken));
        assertThat(saved.getTokenHash()).isNotEqualTo(rawToken);
        assertThat(saved.getExpiresAt()).isEqualTo(expectedExpiry);
        assertThat(dataCaptor.getValue().userId()).isEqualTo(7L);
        assertThat(dataCaptor.getValue().recipientEmail().value()).isEqualTo("ada@example.com");
        assertThat(dataCaptor.getValue().expiresAt()).isEqualTo(expectedExpiry);
    }

    @Test
    @DisplayName("resetPassword atomically claims valid token and saves new encoded password")
    void resetPassword_validToken_updatesPassword() {
        String rawToken = "valid-raw-token";
        String tokenHash = AuthService.sha256Hex(rawToken);
        Instant now = clock.instant();
        PasswordResetToken token = PasswordResetToken.builder()
                .userId(7L)
                .tokenHash(tokenHash)
                .expiresAt(now.plus(10, ChronoUnit.MINUTES))
                .usedAt(now)
                .build();
        User user = User.builder().email("ada@example.com").passwordHash("oldHash").active(true).build();
        user.setId(7L);

        when(passwordResetTokenRepository.claimValidToken(tokenHash, now)).thenReturn(1);
        when(passwordResetTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(token));
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("NewSecret123!")).thenReturn("newEncodedHash");

        authService.resetPassword(new ResetPasswordRequest("  " + rawToken + " ", "NewSecret123!"));

        verify(userRepository).save(user);
        assertThat(user.getPasswordHash()).isEqualTo("newEncodedHash");
    }

    @Test
    @DisplayName("resetPassword rejects invalid, expired, or already-used tokens")
    void resetPassword_unclaimedToken_throwsBadRequest() {
        String rawToken = "used-or-expired";
        when(passwordResetTokenRepository.claimValidToken(eq(AuthService.sha256Hex(rawToken)), any()))
                .thenReturn(0);

        assertThatThrownBy(() -> authService.resetPassword(new ResetPasswordRequest(rawToken, "NewSecret123!")))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Invalid or expired password reset link");

        verify(userRepository, never()).save(any());
    }
}

