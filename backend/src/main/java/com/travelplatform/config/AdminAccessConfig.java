package com.travelplatform.config;

import com.travelplatform.service.CurrentUserProvider;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.handler.MappedInterceptor;

@Configuration
public class AdminAccessConfig {
    /** Check access before MVC binds the request body, including for malformed requests. */
    @Bean
    MappedInterceptor adminAccessInterceptor(CurrentUserProvider currentUser) {
        return new MappedInterceptor(new String[]{"/api/v1/admin/**"}, new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                if (!request.isUserInRole("ADMIN")) {
                    throw new AccessDeniedException("Administrator access required");
                }
                // A signed token can outlive the account's active status.
                currentUser.currentUserId();
                return true;
            }
        });
    }
}
