package com.travelplatform.controller;

import com.travelplatform.dto.request.ItineraryItemRequest;
import com.travelplatform.dto.request.ReorderItemsRequest;
import com.travelplatform.dto.request.TripRequest;
import com.travelplatform.dto.response.ApiResponse;
import com.travelplatform.dto.response.ItineraryItemResponse;
import com.travelplatform.dto.response.TripResponse;
import com.travelplatform.service.TripService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/trips")
@RequiredArgsConstructor
@PreAuthorize("hasRole('USER')")
@Tag(name = "Itinerary Planner", description = "Manage a traveler's private trips and itinerary items")
public class TripController {

    private final TripService tripService;

    @GetMapping
    @Operation(summary = "List the authenticated user's trips")
    public ResponseEntity<ApiResponse<List<TripResponse>>> getTrips(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(tripService.getTrips(authentication.getName())));
    }

    @GetMapping("/{tripId}")
    @Operation(summary = "Get a trip and its day-by-day itinerary")
    public ResponseEntity<ApiResponse<TripResponse>> getTrip(
            @PathVariable Long tripId,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                tripService.getTrip(tripId, authentication.getName())));
    }

    @PostMapping
    @Operation(summary = "Create a trip and its days")
    public ResponseEntity<ApiResponse<TripResponse>> createTrip(
            @Valid @RequestBody TripRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        tripService.createTrip(request, authentication.getName())));
    }

    @PutMapping("/{tripId}")
    @Operation(summary = "Update an owned trip")
    public ResponseEntity<ApiResponse<TripResponse>> updateTrip(
            @PathVariable Long tripId,
            @Valid @RequestBody TripRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                tripService.updateTrip(tripId, request, authentication.getName())));
    }

    @DeleteMapping("/{tripId}")
    @Operation(summary = "Delete an owned trip")
    public ResponseEntity<ApiResponse<Void>> deleteTrip(
            @PathVariable Long tripId,
            Authentication authentication) {
        tripService.deleteTrip(tripId, authentication.getName());
        return ResponseEntity.ok(ApiResponse.success("Trip deleted successfully", null));
    }

    @PostMapping("/{tripId}/days/{dayNumber}/items")
    @Operation(summary = "Add an item to an owned trip day")
    public ResponseEntity<ApiResponse<ItineraryItemResponse>> addItem(
            @PathVariable Long tripId,
            @PathVariable Short dayNumber,
            @Valid @RequestBody ItineraryItemRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(tripService.addItem(
                        tripId, dayNumber, request, authentication.getName())));
    }

    @PutMapping("/{tripId}/days/{dayNumber}/items/{itemId}")
    @Operation(summary = "Update an item on an owned trip day")
    public ResponseEntity<ApiResponse<ItineraryItemResponse>> updateItem(
            @PathVariable Long tripId,
            @PathVariable Short dayNumber,
            @PathVariable Long itemId,
            @Valid @RequestBody ItineraryItemRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(tripService.updateItem(
                tripId, dayNumber, itemId, request, authentication.getName())));
    }

    @PatchMapping("/{tripId}/days/{dayNumber}/items/order")
    @Operation(summary = "Reorder all items on an owned trip day")
    public ResponseEntity<ApiResponse<List<ItineraryItemResponse>>> reorderItems(
            @PathVariable Long tripId,
            @PathVariable Short dayNumber,
            @Valid @RequestBody ReorderItemsRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(tripService.reorderItems(
                tripId, dayNumber, request, authentication.getName())));
    }

    @DeleteMapping("/{tripId}/days/{dayNumber}/items/{itemId}")
    @Operation(summary = "Remove an item from an owned trip day")
    public ResponseEntity<ApiResponse<Void>> removeItem(
            @PathVariable Long tripId,
            @PathVariable Short dayNumber,
            @PathVariable Long itemId,
            Authentication authentication) {
        tripService.removeItem(tripId, dayNumber, itemId, authentication.getName());
        return ResponseEntity.ok(ApiResponse.success("Itinerary item removed successfully", null));
    }
}
