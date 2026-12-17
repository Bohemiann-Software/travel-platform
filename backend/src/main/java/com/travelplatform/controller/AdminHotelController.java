package com.travelplatform.controller;

import com.travelplatform.dto.request.HotelCatalogSelectionRequest;
import com.travelplatform.dto.response.ApiResponse;
import com.travelplatform.dto.response.HotelSummaryResponse;
import com.travelplatform.service.HotelService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/hotels")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "Admin Hotels", description = "Hotel catalog operations for package management")
public class AdminHotelController {

    private final HotelService hotelService;

    @GetMapping
    @Operation(summary = "List hotels stored in the local catalog")
    public ResponseEntity<ApiResponse<List<HotelSummaryResponse>>> list() {
        return ResponseEntity.ok(ApiResponse.success(hotelService.listStoredHotels()));
    }

    @PostMapping("/select")
    @Operation(summary = "Save a hotel search result to the local catalog")
    public ResponseEntity<ApiResponse<HotelSummaryResponse>> select(
            @Valid @RequestBody HotelCatalogSelectionRequest request) {
        HotelSummaryResponse hotel = hotelService.storeSearchSelection(
                request.getSource(), request.getExternalId(), request.getSearch());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(hotel));
    }
}
