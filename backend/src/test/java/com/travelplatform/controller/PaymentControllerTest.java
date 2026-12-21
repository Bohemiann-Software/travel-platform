package com.travelplatform.controller;

import com.travelplatform.config.JwtUtils;
import com.travelplatform.config.PaymentProperties;
import com.travelplatform.dto.response.PaymentResponse;
import com.travelplatform.dto.response.PaymentStartResponse;
import com.travelplatform.entity.PaymentStatus;
import com.travelplatform.exception.InvalidBookingStateException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.service.PaymentService;
import com.travelplatform.service.PaymentService.CallbackOutcome;
import com.travelplatform.service.gateway.PaymentGatewayException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PaymentController.class)
@AutoConfigureMockMvc(addFilters = false)
class PaymentControllerTest {

    private static final String RETURN_URL = "https://app.example.test/payment-result";
    private static final String TOKEN = "secret-checkout-token";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private PaymentService paymentService;

    @MockBean
    private PaymentProperties paymentProperties;

    @MockBean
    private JwtUtils jwtUtils;

    @BeforeEach
    void returnUrl() {
        when(paymentProperties.getFrontendReturnUrl()).thenReturn(RETURN_URL);
    }

    // ---- POST /api/v1/bookings/{id}/payments ----

    @Test
    @DisplayName("POST /api/v1/bookings/{id}/payments returns 201 and the payment page in the ApiResponse envelope")
    void start_returns201WithEnvelope() throws Exception {
        when(paymentService.start(42L)).thenReturn(
                new PaymentStartResponse(55L, PaymentStatus.PENDING, "https://pay.example.test/page"));

        mockMvc.perform(post("/api/v1/bookings/42/payments"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.paymentId").value(55))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.paymentPageUrl").value("https://pay.example.test/page"));
    }

    @Test
    @DisplayName("start answers 404 for a booking that is not the caller's")
    void start_unknownBooking_returns404() throws Exception {
        when(paymentService.start(42L)).thenThrow(new ResourceNotFoundException("Booking not found with id: 42"));

        mockMvc.perform(post("/api/v1/bookings/42/payments"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("start answers 409 for a booking that cannot be paid")
    void start_notPayable_returns409() throws Exception {
        when(paymentService.start(42L)).thenThrow(new InvalidBookingStateException("Only bookings waiting for payment can be paid"));

        mockMvc.perform(post("/api/v1/bookings/42/payments"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("start answers 502 with a plain message when the gateway fails")
    void start_gatewayFails_returns502() throws Exception {
        when(paymentService.start(42L)).thenThrow(new PaymentGatewayException("iyzico said: internal detail"));

        MvcResult result = mockMvc.perform(post("/api/v1/bookings/42/payments"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.success").value(false))
                .andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("internal detail");
    }

    // ---- POST /api/v1/payments ----

    @Test
    @DisplayName("POST /api/v1/payments opens one checkout for several bookings")
    void startTogether_returns201() throws Exception {
        when(paymentService.start(java.util.List.of(41L, 42L))).thenReturn(
                new PaymentStartResponse(55L, PaymentStatus.PENDING, "https://pay.example.test/both"));

        mockMvc.perform(post("/api/v1/payments")
                        .contentType("application/json").content("{\"bookingIds\":[41,42]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.paymentPageUrl").value("https://pay.example.test/both"));
    }

    @Test
    @DisplayName("POST /api/v1/payments without a booking is rejected")
    void startTogether_empty_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/payments")
                        .contentType("application/json").content("{\"bookingIds\":[]}"))
                .andExpect(status().isBadRequest());
    }

    // ---- GET /api/v1/payments/{id} ----

    @Test
    @DisplayName("GET /api/v1/payments/{id} returns 200 with the payment and no gateway details")
    void get_returnsPayment() throws Exception {
        when(paymentService.getById(55L)).thenReturn(new PaymentResponse(55L, 42L, PaymentStatus.SUCCEEDED,
                new BigDecimal("1250.50"), "TRY", Instant.parse("2026-12-10T10:00:00Z")));

        MvcResult result = mockMvc.perform(get("/api/v1/payments/55"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(55))
                .andExpect(jsonPath("$.data.bookingId").value(42))
                .andExpect(jsonPath("$.data.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.data.amount").value(1250.50))
                .andExpect(jsonPath("$.data.currency").value("TRY"))
                .andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("token");
    }

    @Test
    @DisplayName("GET /api/v1/payments/{id} answers 404 for a payment that is not the caller's")
    void get_otherUsersPayment_returns404() throws Exception {
        when(paymentService.getById(55L)).thenThrow(new ResourceNotFoundException("Payment not found with id: 55"));

        mockMvc.perform(get("/api/v1/payments/55"))
                .andExpect(status().isNotFound());
    }

    // ---- POST /api/v1/payments/iyzico/callback ----

    @ParameterizedTest
    @CsvSource({"success", "failed", "pending"})
    @DisplayName("the callback redirects (303) to the frontend with the booking number and the outcome")
    void callback_redirectsToFrontend(String outcome) throws Exception {
        when(paymentService.handleCallback(TOKEN)).thenReturn(new CallbackOutcome("PRN-2HT6", outcome));

        MvcResult result = mockMvc.perform(post("/api/v1/payments/iyzico/callback").param("token", TOKEN))
                .andExpect(status().isSeeOther())
                .andReturn();

        String location = result.getResponse().getHeader(HttpHeaders.LOCATION);
        assertThat(location).isEqualTo(RETURN_URL + "?bookingNumber=PRN-2HT6&status=" + outcome);
        assertThat(location).doesNotContain(TOKEN);
        assertThat(result.getResponse().getContentAsString()).doesNotContain(TOKEN);
    }

    @Test
    @DisplayName("an unknown token redirects with status=failed and no booking number")
    void callback_unknownToken_redirectsWithoutBookingNumber() throws Exception {
        when(paymentService.handleCallback("nope")).thenReturn(new CallbackOutcome(null, "failed"));

        MvcResult result = mockMvc.perform(post("/api/v1/payments/iyzico/callback").param("token", "nope"))
                .andExpect(status().isSeeOther())
                .andReturn();

        assertThat(result.getResponse().getHeader(HttpHeaders.LOCATION)).isEqualTo(RETURN_URL + "?status=failed");
    }

    @Test
    @DisplayName("a callback without a token redirects with status=failed instead of an error page")
    void callback_missingToken_redirectsFailed() throws Exception {
        when(paymentService.handleCallback(null)).thenReturn(new CallbackOutcome(null, "failed"));

        MvcResult result = mockMvc.perform(post("/api/v1/payments/iyzico/callback"))
                .andExpect(status().isSeeOther())
                .andReturn();

        assertThat(result.getResponse().getHeader(HttpHeaders.LOCATION)).isEqualTo(RETURN_URL + "?status=failed");
    }
}
