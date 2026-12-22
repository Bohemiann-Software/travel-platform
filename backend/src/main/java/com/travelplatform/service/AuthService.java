package com.travelplatform.service;

import com.travelplatform.config.JwtUtils;
import com.travelplatform.config.PasswordResetProperties;
import com.travelplatform.dto.request.ForgotPasswordRequest;
import com.travelplatform.dto.request.LoginRequest;
import com.travelplatform.dto.request.RegisterRequest;
import com.travelplatform.dto.request.ResetPasswordRequest;
import com.travelplatform.dto.response.AuthResponse;
import com.travelplatform.dto.response.UserResponse;
import com.travelplatform.entity.EmailAddress;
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
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Service class handling authentication, registration, password reset, and token issuance.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class AuthService {

    private static final int RESET_TOKEN_BYTES = 32;
    private static final String INVALID_RESET_TOKEN_MESSAGE = "Invalid or expired password reset link";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;
    private final UserMapper userMapper;
    private final CurrentUserProvider currentUserProvider;
    private final EmailService emailService;
    private final PasswordResetProperties passwordResetProperties;
    private final Clock clock;

    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new BadRequestException("An account with this email already exists: " + normalizedEmail);
        }

        Role userRole = roleRepository.findByName(RoleType.ROLE_USER)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleType.ROLE_USER).build()));

        User user = User.builder()
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .firstName(request.getFirstName().trim())
                .lastName(request.getLastName().trim())
                .phoneNumber(request.getPhoneNumber())
                .active(true)
                .roles(new HashSet<>(Collections.singletonList(userRole)))
                .build();

        User savedUser = userRepository.save(user);

        emailService.sendRegistration(new RegistrationEmailData(
                savedUser.getId(), new EmailAddress(savedUser.getEmail()), savedUser.getFirstName()));

        List<String> roleNames = savedUser.getRoles().stream()
                .map(r -> r.getName().name())
                .collect(Collectors.toList());

        String token = jwtUtils.generateToken(savedUser.getEmail(), roleNames);
        UserResponse userResponse = userMapper.toSelfResponse(savedUser);

        return AuthResponse.builder()
                .token(token)
                .tokenType("Bearer")
                .user(userResponse)
                .build();
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new BadCredentialsException("Invalid email or password");
        }

        if (!user.isActive()) {
            throw new BadRequestException("This account is currently deactivated. Please contact support.");
        }

        List<String> roleNames = user.getRoles().stream()
                .map(r -> r.getName().name())
                .collect(Collectors.toList());

        String token = jwtUtils.generateToken(user.getEmail(), roleNames);
        UserResponse userResponse = userMapper.toSelfResponse(user);

        return AuthResponse.builder()
                .token(token)
                .tokenType("Bearer")
                .user(userResponse)
                .build();
    }

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser() {
        Long userId = currentUserProvider.currentUserId();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AuthenticationCredentialsNotFoundException("Authenticated user not found"));
        return userMapper.toSelfResponse(user);
    }

    /**
     * Issues a single-use password reset token and schedules the reset email for active accounts.
     * Unknown or deactivated emails return silently to avoid account enumeration (UC-03 A1).
     */
    public void requestPasswordReset(ForgotPasswordRequest request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);
        userRepository.findByEmail(normalizedEmail)
                .filter(User::isActive)
                .ifPresent(this::issueResetTokenAndSendEmail);
    }

    /**
     * Validates a single-use password reset token atomically and updates the user's password hash.
     */
    public void resetPassword(ResetPasswordRequest request) {
        String rawToken = request.getToken() == null ? "" : request.getToken().trim();
        if (rawToken.isEmpty()) {
            throw new BadRequestException(INVALID_RESET_TOKEN_MESSAGE);
        }

        String tokenHash = sha256Hex(rawToken);
        Instant now = clock.instant();
        if (passwordResetTokenRepository.claimValidToken(tokenHash, now) != 1) {
            throw new BadRequestException(INVALID_RESET_TOKEN_MESSAGE);
        }

        PasswordResetToken token = passwordResetTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BadRequestException(INVALID_RESET_TOKEN_MESSAGE));
        User user = userRepository.findById(token.getUserId())
                .filter(User::isActive)
                .orElseThrow(() -> new BadRequestException(INVALID_RESET_TOKEN_MESSAGE));

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
    }

    private void issueResetTokenAndSendEmail(User user) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(passwordResetProperties.getExpirationMinutes(), ChronoUnit.MINUTES);

        passwordResetTokenRepository.invalidateUnusedForUser(user.getId(), now);

        String rawToken = generateRawToken();
        passwordResetTokenRepository.save(PasswordResetToken.builder()
                .userId(user.getId())
                .tokenHash(sha256Hex(rawToken))
                .expiresAt(expiresAt)
                .build());

        emailService.sendPasswordReset(
                new PasswordResetEmailData(user.getId(), new EmailAddress(user.getEmail()), user.getFirstName(), expiresAt),
                rawToken);
    }

    private static String generateRawToken() {
        byte[] bytes = new byte[RESET_TOKEN_BYTES];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable", e);
        }
    }
}
