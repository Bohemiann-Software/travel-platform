package com.travelplatform.service;

import com.travelplatform.entity.User;
import com.travelplatform.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtCurrentUserProviderTest {

    private static final String EMAIL = "ada@example.com";

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private JwtCurrentUserProvider provider;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    /** What JwtAuthenticationFilter puts into the context for a valid token. */
    private void authenticateAs(String email) {
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(email, null, List.of()));
    }

    private User user(Long id, boolean active) {
        User user = User.builder().email(EMAIL).active(active).build();
        user.setId(id);
        return user;
    }

    @Test
    @DisplayName("returns the id of the user whose email is in the token")
    void currentUserId_authenticated_returnsUserId() {
        authenticateAs(EMAIL);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user(42L, true)));

        assertThat(provider.currentUserId()).isEqualTo(42L);
    }

    @Test
    @DisplayName("rejects a request with no authentication")
    void currentUserId_noAuthentication_throws() {
        assertThatThrownBy(() -> provider.currentUserId()).isInstanceOf(AuthenticationException.class);

        verifyNoInteractions(userRepository);
    }

    @Test
    @DisplayName("rejects an anonymous request")
    void currentUserId_anonymous_throws() {
        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                "key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));

        assertThatThrownBy(() -> provider.currentUserId()).isInstanceOf(AuthenticationException.class);

        verifyNoInteractions(userRepository);
    }

    @Test
    @DisplayName("rejects a token whose user no longer exists")
    void currentUserId_unknownEmail_throws() {
        authenticateAs(EMAIL);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> provider.currentUserId()).isInstanceOf(AuthenticationException.class);
    }

    @Test
    @DisplayName("rejects a deactivated user, even with a token that is still valid")
    void currentUserId_inactiveUser_throws() {
        authenticateAs(EMAIL);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user(42L, false)));

        assertThatThrownBy(() -> provider.currentUserId()).isInstanceOf(AuthenticationException.class);
    }
}
