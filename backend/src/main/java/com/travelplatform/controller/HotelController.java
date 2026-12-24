package com.travelplatform.controller;

import com.travelplatform.dto.request.HotelSearchRequest;
import com.travelplatform.dto.response.ApiResponse;
import com.travelplatform.dto.response.HotelDetailResponse;
import com.travelplatform.dto.response.HotelSearchResponse;
import com.travelplatform.dto.response.HotelSummaryResponse;
import com.travelplatform.service.HotelService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Hotel search and detail (FR-10 to FR-12, UC-06).
 *
 * Public endpoints: a guest may search and open a hotel; only booking needs an
 * account (requirements v1.1, UT-01).
 *
 * Thin controller: it parses the request, delegates to the service and wraps
 * the result in the standard envelope.
 */
@RestController
@RequestMapping("/api/v1/hotels")
@RequiredArgsConstructor
@Tag(name = "Hotels", description = "Hotel search, filtering, comparison and room options")
public class HotelController {

    private final HotelService hotelService;

    @GetMapping("/search")
    @Operation(summary = "Search hotels by city and dates",
            description = "Returns one offer per hotel for the stay, filtered, sorted and paged. "
                    + "When the external provider cannot answer, the page is served from seeded "
                    + "data and fallbackData is true.")
    public ResponseEntity<ApiResponse<HotelSearchResponse>> search(
            @Valid @ModelAttribute HotelSearchRequest request) {
        HotelSearchResponse response = hotelService.search(request);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/offers/{source}/{externalId}")
    @Operation(summary = "Room options of one hotel",
            description = "Every room option of the hotel for the requested stay, cheapest first.")
    public ResponseEntity<ApiResponse<HotelDetailResponse>> getOffers(
            @PathVariable String source,
            @PathVariable String externalId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut,
            @RequestParam(defaultValue = "2") int adults,
            @RequestParam(defaultValue = "1") int rooms,
            @RequestParam(required = false) String currency) {
        HotelDetailResponse response =
                hotelService.getDetail(source, externalId, checkIn, checkOut, adults, rooms, currency);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a stored hotel record",
            description = "Hotels are stored locally when a search shows them or a booking or package uses them. "
                    + "This returns the stored record without provider availability.")
    public ResponseEntity<ApiResponse<HotelSummaryResponse>> getStored(@PathVariable Long id) {
        HotelSummaryResponse response = hotelService.getStoredHotel(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
