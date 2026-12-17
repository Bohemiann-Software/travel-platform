package com.travelplatform.controller;

import com.travelplatform.dto.request.RecommendationQuery;
import com.travelplatform.dto.response.ApiResponse;
import com.travelplatform.dto.response.HotelRecommendationResponse;
import com.travelplatform.dto.response.PackageRecommendationResponse;
import com.travelplatform.service.recommendation.RecommendationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/recommendations")
@PreAuthorize("hasAnyRole('USER', 'ADMIN')")
@RequiredArgsConstructor
@Tag(name = "Recommendations", description = "Ranked for the current traveler, with popular items as a fallback")
public class RecommendationController {
    private final RecommendationService recommendations;

    @GetMapping("/hotels")
    @Operation(summary = "Recommend stored hotels to the current traveler")
    public ResponseEntity<ApiResponse<List<HotelRecommendationResponse>>> getHotelRecommendations(
            @Valid @ParameterObject @ModelAttribute RecommendationQuery query) {
        return ResponseEntity.ok(ApiResponse.success(recommendations.hotelCards(query.getLimit())));
    }

    @GetMapping("/packages")
    @Operation(summary = "Recommend active packages to the current traveler")
    public ResponseEntity<ApiResponse<List<PackageRecommendationResponse>>> getPackageRecommendations(
            @Valid @ParameterObject @ModelAttribute RecommendationQuery query) {
        return ResponseEntity.ok(ApiResponse.success(recommendations.packageCards(query.getLimit())));
    }
}
