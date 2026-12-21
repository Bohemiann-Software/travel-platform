package com.travelplatform.controller;

import com.travelplatform.config.JwtUtils;
import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.dto.response.BookingResponse;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.InvalidBookingStateException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.service.BookingCancellationService;
import com.travelplatform.service.BookingService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BookingController.class)
@AutoConfigureMockMvc(addFilters = false)
class BookingControllerTest {

    private static final String VALID_BODY = """
            {
              "itemType": "FLIGHT",
              "externalOfferId": "OFFER-1",
              "travelerCount": 2,
              "serviceStartDate": "2026-12-01",
              "serviceEndDate": "2026-12-05",
              "totalAmount": 1500.00,
              "currency": "TRY"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private BookingService bookingService;
    @MockBean
    private BookingCancellationService bookingCancellationService;

    @MockBean
    private JwtUtils jwtUtils;

    private BookingResponse response(Long id, BookingStatus status) {
        return BookingResponse.builder()
                .id(id)
                .bookingNumber("PRN-AAAA")
                .itemType(BookingItemType.FLIGHT)
                .externalOfferId("OFFER-1")
                .status(status)
                .travelerCount((short) 2)
                .serviceStartDate(LocalDate.of(2026, 12, 1))
                .serviceEndDate(LocalDate.of(2026, 12, 5))
                .totalAmount(new BigDecimal("1500.00"))
                .currency("TRY")
                .build();
    }

    // ---- POST /api/v1/bookings ----

    @Test
    @DisplayName("POST /api/v1/bookings returns 201 and the new booking in the ApiResponse envelope")
    void post_validRequest_returns201WithEnvelope() throws Exception {
        when(bookingService.create(any(CreateBookingRequest.class)))
                .thenReturn(response(1L, BookingStatus.PENDING_PAYMENT));

        mockMvc.perform(post("/api/v1/bookings").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.data.bookingNumber").value("PRN-AAAA"));
    }

    @Test
    @DisplayName("POST /api/v1/bookings returns 400 with the failing field when the body is invalid")
    void post_invalidBody_returns400WithFieldErrors() throws Exception {
        String body = VALID_BODY.replace("\"travelerCount\": 2", "\"travelerCount\": 0");

        mockMvc.perform(post("/api/v1/bookings").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data.travelerCount").exists());
    }

    @Test
    @DisplayName("POST /api/v1/bookings returns 400 with the message when the service rejects the request")
    void post_serviceThrowsBadRequest_returns400() throws Exception {
        when(bookingService.create(any(CreateBookingRequest.class)))
                .thenThrow(new BadRequestException("A flight booking needs an externalOfferId"));

        mockMvc.perform(post("/api/v1/bookings").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("A flight booking needs an externalOfferId"));
    }

    @Test
    @DisplayName("POST /api/v1/bookings returns 400 (not 500) when itemType is not a known value")
    void post_unknownItemType_returns400() throws Exception {
        String body = VALID_BODY.replace("\"FLIGHT\"", "\"CAR\"");

        mockMvc.perform(post("/api/v1/bookings").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("POST /api/v1/bookings returns 400 (not 500) when the body is not valid JSON")
    void post_malformedJson_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/bookings").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("GET /api/v1/bookings/{id} returns 400 (not 500) when the id is not a number")
    void get_nonNumericId_returns400() throws Exception {
        mockMvc.perform(get("/api/v1/bookings/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    // ---- GET ----

    @Test
    @DisplayName("GET /api/v1/bookings/{id} returns 200 with the booking")
    void get_found_returns200() throws Exception {
        when(bookingService.getById(5L)).thenReturn(response(5L, BookingStatus.CONFIRMED));

        mockMvc.perform(get("/api/v1/bookings/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(5))
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
    }

    @Test
    @DisplayName("GET /api/v1/bookings/{id} returns 404 when the booking is missing")
    void get_missing_returns404() throws Exception {
        when(bookingService.getById(99L)).thenThrow(new ResourceNotFoundException("Booking not found with id: 99"));

        mockMvc.perform(get("/api/v1/bookings/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Booking not found with id: 99"));
    }

    @Test
    @DisplayName("GET /api/v1/bookings returns 200 and an array of bookings")
    void list_returns200AndArray() throws Exception {
        when(bookingService.listForCurrentUser()).thenReturn(List.of(
                response(2L, BookingStatus.CONFIRMED), response(1L, BookingStatus.PENDING_PAYMENT)));

        mockMvc.perform(get("/api/v1/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].id").value(2));
    }

    @Test
    @DisplayName("GET /api/v1/bookings returns 200 and an empty array when there are no bookings")
    void list_empty_returns200AndEmptyArray() throws Exception {
        when(bookingService.listForCurrentUser()).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    // ---- POST /api/v1/bookings/{id}/cancel ----

    @Test
    @DisplayName("POST /api/v1/bookings/{id}/cancel returns 200 with the cancelled booking")
    void cancel_ok_returns200() throws Exception {
        when(bookingCancellationService.cancel(5L)).thenReturn(response(5L, BookingStatus.CANCELLED));

        mockMvc.perform(post("/api/v1/bookings/5/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }

    @Test
    @DisplayName("POST /api/v1/bookings/{id}/cancel returns 409 with the message when the booking cannot be cancelled")
    void cancel_confirmed_returns409WithMessage() throws Exception {
        when(bookingCancellationService.cancel(5L))
                .thenThrow(new InvalidBookingStateException("Only bookings waiting for payment can be cancelled"));

        mockMvc.perform(post("/api/v1/bookings/5/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Only bookings waiting for payment can be cancelled"));
    }

    @Test
    @DisplayName("POST /api/v1/bookings/{id}/cancel returns 409 when the booking was changed at the same time")
    void cancel_optimisticLock_returns409() throws Exception {
        when(bookingCancellationService.cancel(5L)).thenThrow(new ObjectOptimisticLockingFailureException("Booking", 5L));

        mockMvc.perform(post("/api/v1/bookings/5/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The booking was changed at the same time, please try again"));
    }
}
