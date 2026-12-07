package com.travelplatform.service;

import com.travelplatform.entity.User;
import com.travelplatform.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * Reads the caller from the security context, where JwtAuthenticationFilter puts the email of a valid
 * token, and looks that user up. The user is checked on every call because a token stays valid for 24
 * hours even if the account is deleted or deactivated in the meantime.
 */
@Service
@RequiredArgsConstructor
public class JwtCurrentUserProvider implements CurrentUserProvider {

    private final UserRepository userRepository;

    @Override
    public Long currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication instanceof AnonymousAuthenticationToken) {
            throw new AuthenticationCredentialsNotFoundException("No authenticated user");
        }
        return userRepository.findByEmail(authentication.getName())
                .filter(User::isActive)
                .map(User::getId)
                .orElseThrow(() -> new AuthenticationCredentialsNotFoundException(
                        "The authenticated user does not exist or is not active"));
    }
}
