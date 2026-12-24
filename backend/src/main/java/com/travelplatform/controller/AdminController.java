package com.travelplatform.controller;

import com.travelplatform.dto.request.ActivityRequest;
import com.travelplatform.dto.response.ActivityResponse;
import com.travelplatform.dto.response.AdminBookingResponse;
import com.travelplatform.dto.response.AdminPage;
import com.travelplatform.dto.response.AdminReports;
import com.travelplatform.service.AdminService;
import com.travelplatform.service.AdminRefundRetry;
import com.travelplatform.service.BookingCancellationService;
import com.travelplatform.service.BookingTransitioner;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.dto.response.ApiResponse;
import com.travelplatform.dto.response.UserResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminController {
    private final AdminService admin;
    private final ObjectProvider<AdminRefundRetry> refundRetry;
    private final BookingCancellationService bookingCancellations;
    private final BookingTransitioner bookingTransitioner;

    @GetMapping("/activities")
    public ResponseEntity<ApiResponse<AdminPage<ActivityResponse>>> activities(@RequestParam(defaultValue = "0") int page) {
        return ResponseEntity.ok(ApiResponse.success(admin.activities(page)));
    }

    @PostMapping("/activities")
    public ResponseEntity<ApiResponse<ActivityResponse>> create(@Valid @RequestBody ActivityRequest input) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(admin.create(input)));
    }

    @PutMapping("/activities/{id}")
    public ResponseEntity<ApiResponse<ActivityResponse>> edit(@PathVariable long id, @Valid @RequestBody ActivityRequest input) {
        return ResponseEntity.ok(ApiResponse.success(admin.edit(id, input)));
    }

    @DeleteMapping("/activities/{id}")
    public ResponseEntity<Void> deactivate(@PathVariable long id) {
        admin.deactivate(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/users")
    public ResponseEntity<ApiResponse<AdminPage<UserResponse>>> users(@RequestParam(defaultValue = "0") int page,
                                                                       @RequestParam(required = false) String search) {
        return ResponseEntity.ok(ApiResponse.success(admin.users(page, search)));
    }

    @DeleteMapping("/users/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable long id, Principal caller) {
        admin.deleteUser(id, caller.getName());
        return ResponseEntity.noContent().build();
    }

    public record AccountStatus(@NotNull Boolean active) {}

    @PatchMapping("/users/{id}")
    public ResponseEntity<ApiResponse<UserResponse>> updateUser(@PathVariable long id, @Valid @RequestBody AccountStatus input,
                                               Principal caller) {
        return ResponseEntity.ok(ApiResponse.success(admin.setActive(id, input.active(), caller.getName())));
    }

    @GetMapping("/bookings")
    public ResponseEntity<ApiResponse<AdminPage<AdminBookingResponse>>> bookings(@RequestParam(defaultValue = "0") int page,
                                                                               @RequestParam(required = false) String search,
                                                                               @RequestParam(required = false) Long userId) {
        return ResponseEntity.ok(ApiResponse.success(admin.bookings(page, search, userId)));
    }

    @PostMapping("/bookings/{id}/cancel")
    public ResponseEntity<Void> cancelBooking(@PathVariable long id) {
        bookingCancellations.cancelByAdmin(id);
        return ResponseEntity.noContent().build();
    }

    /** Ends a confirmed booking before its dates pass, which also opens it for a review. */
    @PostMapping("/bookings/{id}/complete")
    public ResponseEntity<Void> completeBooking(@PathVariable long id) {
        bookingTransitioner.apply(id, BookingStatus.COMPLETED);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/statistics")
    public ResponseEntity<ApiResponse<AdminReports.Statistics>> statistics() {
        return ResponseEntity.ok(ApiResponse.success(admin.statistics()));
    }

    @GetMapping("/reviews")
    public ResponseEntity<ApiResponse<AdminReports.Reviews>> reviews(@RequestParam(defaultValue = "0") int page) {
        return ResponseEntity.ok(ApiResponse.success(admin.reviews(page)));
    }

    @GetMapping("/refunds")
    public ResponseEntity<ApiResponse<AdminReports.Refunds>> refunds(@RequestParam(defaultValue = "0") int page) {
        return ResponseEntity.ok(ApiResponse.success(admin.refunds(page, refundRetry.getIfAvailable() != null)));
    }

    @PostMapping("/refunds/{id}/retry")
    public ResponseEntity<ApiResponse<Void>> retry(@PathVariable long id) {
        var service = refundRetry.getIfAvailable();
        if (service == null) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiResponse.error("Refund retry is unavailable until the payment service is connected"));
        }
        service.retry(id);
        return ResponseEntity.accepted().body(ApiResponse.success("Refund retry requested", null));
    }
}
