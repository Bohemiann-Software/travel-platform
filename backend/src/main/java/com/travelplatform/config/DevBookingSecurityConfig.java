package com.travelplatform.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;

/**
 * DEV ONLY. There is no JWT filter yet, so the main security chain answers 403 to every protected route.
 * This extra chain, checked first, lets the bookings routes through without a token so the API can be
 * tried locally. Remove it when the JWT filter exists. It is never active outside the dev profile.
 */
@Configuration
@Profile("dev")
public class DevBookingSecurityConfig {

    @Bean
    @Order(1)
    public SecurityFilterChain devBookingsChain(HttpSecurity http) throws Exception {
        http
                .securityMatcher("/api/v1/bookings/**")
                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        return http.build();
    }
}
