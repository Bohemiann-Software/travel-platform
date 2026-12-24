package com.travelplatform.controller;

import com.travelplatform.dto.request.FlightSearchRequest;
import com.travelplatform.dto.response.AirportResponse;
import com.travelplatform.dto.response.ApiResponse;
import com.travelplatform.dto.response.FlightOfferResponse;
import com.travelplatform.dto.response.FlightSearchResponse;
import com.travelplatform.service.AirportCatalog;
import com.travelplatform.service.FlightService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Flight search, offer detail and airport lookup (FR-07 to FR-10, UC-03).
 *
 * Public endpoints: a guest may search and compare flights; only booking needs an
 * account (requirements v1.1, UT-01).
 *
 * Thin controller: it parses the request, delegates to the service and wraps the
 * result in the standard envelope.
 */
@RestController
@RequestMapping("/api/v1/flights")
@RequiredArgsConstructor
@Tag(name = "Flights", description = "Flight search, filtering, comparison and airport lookup")
public class FlightController {

    private static final int MAX_AIRPORTS = 50;
    private static final int MAX_COUNTRY_AIRPORTS = 200;

    private final FlightService flightService;
    private final AirportCatalog airportCatalog;

    @GetMapping("/search")
    @Operation(summary = "Search flights by route and date",
            description = "Returns the offers of the route, filtered, sorted and paged, with the numbers "
                    + "of the filter panel. Prices are per passenger (total divided by everyone who travels) in the platform currency. When the "
                    + "external provider cannot answer, the page is served from sample data and "
                    + "fallbackData is true.")
    public ResponseEntity<ApiResponse<FlightSearchResponse>> search(
            @Valid @ModelAttribute FlightSearchRequest request) {
        FlightSearchResponse response = flightService.search(request);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/offers/{offerId}")
    @Operation(summary = "Get one flight offer",
            description = "Asks the provider for the offer again, so the price and availability are current. "
                    + "404 when the offer is unknown or has expired (offers expire after 30 minutes); 400 for a passenger mix that is not allowed (1 to 9 adults, adults plus children at most 9, infants not more than adults).")
    public ResponseEntity<ApiResponse<FlightOfferResponse>> getOffer(
            @PathVariable String offerId,
            @RequestParam(defaultValue = "1") int adults,
            @RequestParam(defaultValue = "0") int children,
            @RequestParam(defaultValue = "0") int infants) {
        FlightOfferResponse response = flightService.getOffer(offerId, adults, children, infants);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/airports")
    @Operation(summary = "Find airports",
            description = "Airports whose code, city, name or country matches the text, best match first. "
                    + "Matching ignores case and accents. Without text, the first airports of the list. The limit is kept between 1 and 50.")
    public ResponseEntity<ApiResponse<List<AirportResponse>>> airports(
            @RequestParam(required = false, defaultValue = "") String query,
            @RequestParam(defaultValue = "8") int limit,
            @RequestParam(required = false) String country) {
        if (country != null && !country.isBlank()) {
            // a whole country's list, which the package form shows in a select
            return ResponseEntity.ok(ApiResponse.success(
                    airportCatalog.inCountry(country, Math.min(Math.max(limit, 1), MAX_COUNTRY_AIRPORTS))));
        }
        int boundedLimit = Math.min(Math.max(limit, 1), MAX_AIRPORTS);
        return ResponseEntity.ok(ApiResponse.success(airportCatalog.search(query, boundedLimit)));
    }
}
