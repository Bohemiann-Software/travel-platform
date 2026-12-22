package com.travelplatform.controller;

import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.dto.request.ReorderBookingsRequest;
import com.travelplatform.dto.response.ApiResponse;
import com.travelplatform.dto.response.BookingResponse;
import com.travelplatform.dto.response.CancellationPreviewResponse;
import com.travelplatform.service.BookingCancellationService;
import com.travelplatform.service.BookingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST controller for bookings.
 * Thin controller: delegates all logic to BookingService and returns uniform ApiResponse envelopes.
 */
@RestController
@RequestMapping("/api/v1/bookings")
@RequiredArgsConstructor
@Tag(name = "Bookings", description = "Create, read and cancel the caller's bookings")
public class BookingController {

    private final BookingService bookingService;
    private final BookingCancellationService bookingCancellationService;

    @PostMapping
    @Operation(summary = "Create a booking", description = "Creates a booking waiting for payment (PENDING_PAYMENT)")
    public ResponseEntity<ApiResponse<BookingResponse>> create(@Valid @RequestBody CreateBookingRequest request) {
        BookingResponse response = bookingService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a booking", description = "Returns one of the caller's bookings")
    public ResponseEntity<ApiResponse<BookingResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(bookingService.getById(id)));
    }

    @GetMapping
    @Operation(summary = "List my bookings", description = "Returns the caller's bookings, newest first")
    public ResponseEntity<ApiResponse<List<BookingResponse>>> list() {
        return ResponseEntity.ok(ApiResponse.success(bookingService.listForCurrentUser()));
    }

    @GetMapping("/{id}/cancellation-preview")
    @Operation(summary = "Preview a cancellation", description = "Says whether the booking can be cancelled now and how much would be refunded; changes nothing")
    public ResponseEntity<ApiResponse<CancellationPreviewResponse>> cancellationPreview(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(bookingCancellationService.preview(id)));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel a booking", description = "Cancels a booking; a paid booking is refunded when the cancellation rules allow it")
    public ResponseEntity<ApiResponse<BookingResponse>> cancel(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(bookingCancellationService.cancel(id)));
    }

    @PutMapping("/order")
    @Operation(summary = "Save the order of my bookings", description = "Puts the caller's bookings in the given order, first id on top; the order is shown the next time they open My bookings")
    public ResponseEntity<ApiResponse<Void>> saveOrder(@Valid @RequestBody ReorderBookingsRequest request) {
        bookingService.saveOrder(request.getBookingIds());
        return ResponseEntity.ok(ApiResponse.success("Order saved", null));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a booking from my list", description = "Removes a completed, cancelled or expired booking from the caller's list; the booking itself is kept")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long id) {
        bookingService.deleteForCurrentUser(id);
        return ResponseEntity.ok(ApiResponse.success("Booking removed from your list", null));
    }
}
