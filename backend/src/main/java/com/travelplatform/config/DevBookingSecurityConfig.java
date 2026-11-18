package com.travelplatform.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import java.net.InetAddress;
import java.net.UnknownHostException;

/**
 * DEV ONLY. There is no JWT filter yet, so the main security chain answers 403 to every protected route.
 * This extra chain, checked first, lets the bookings routes through without a token so the API can be
 * tried locally. Remove it when the JWT filter exists. It is never active outside the dev profile, and
 * even in dev it only applies to requests coming from the local machine: the default profile is dev, so a
 * deployment that forgets to set a profile must not expose bookings to the network.
 * (Behind a reverse proxy on the same machine every request looks local; do not run dev behind one.)
 */
@Configuration
@Profile("dev")
public class DevBookingSecurityConfig {

    @Bean
    @Order(1)
    public SecurityFilterChain devBookingsChain(HttpSecurity http) throws Exception {
        RequestMatcher localBookingsRequest = new AndRequestMatcher(
                new AntPathRequestMatcher("/api/v1/bookings/**"),
                request -> isLoopback(request.getRemoteAddr()));

        http
                .securityMatcher(localBookingsRequest)
                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        return http.build();
    }

    private static boolean isLoopback(String address) {
        try {
            return address != null && InetAddress.getByName(address).isLoopbackAddress();
        } catch (UnknownHostException e) {
            return false;
        }
    }
}
