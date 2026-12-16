package com.travelplatform.exception;

import com.travelplatform.dto.response.ApiResponse;
import com.travelplatform.service.gateway.ProviderRateLimitException;
import com.travelplatform.service.gateway.ProviderUnavailableException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerProviderTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    @DisplayName("Rate limit from a provider becomes 429 with a Retry-After header")
    void rateLimitBecomes429WithRetryAfter() {
        ResponseEntity<ApiResponse<Void>> response = handler.handleProviderRateLimit(
                new ProviderRateLimitException("limit", Instant.now().plusSeconds(30)));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(response.getBody().isSuccess()).isFalse();
        long seconds = Long.parseLong(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER));
        assertThat(seconds).isBetween(1L, 30L);
    }

    @Test
    @DisplayName("Rate limit without a reset time has no Retry-After header")
    void rateLimitWithoutResetTime() {
        ResponseEntity<ApiResponse<Void>> response =
                handler.handleProviderRateLimit(new ProviderRateLimitException("limit", null));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(response.getHeaders().containsKey(HttpHeaders.RETRY_AFTER)).isFalse();
    }

    @Test
    @DisplayName("Any other provider failure stays 503")
    void otherProviderFailureStays503() {
        ResponseEntity<ApiResponse<Void>> response =
                handler.handleProviderUnavailable(new ProviderUnavailableException("down"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }
}
