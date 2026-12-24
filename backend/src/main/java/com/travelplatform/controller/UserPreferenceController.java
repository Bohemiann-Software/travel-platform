package com.travelplatform.controller;

import com.travelplatform.dto.request.UpdatePreferencesRequest;
import com.travelplatform.dto.response.ApiResponse;
import com.travelplatform.dto.response.UserPreferenceResponse;
import com.travelplatform.service.UserPreferenceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/users/me/preferences")
@PreAuthorize("hasAnyRole('USER', 'ADMIN')")
@RequiredArgsConstructor
@Tag(name = "Travel preferences")
public class UserPreferenceController {
    private final UserPreferenceService preferences;

    @GetMapping
    @Operation(summary = "Read my travel preferences", description = "Returns empty choices before the first save.")
    public ResponseEntity<ApiResponse<UserPreferenceResponse>> getMyPreferences() {
        return ResponseEntity.ok(ApiResponse.success(preferences.getMyPreferences()));
    }

    @GetMapping("/cities")
    @Operation(summary = "Cities that can be chosen as a preferred city")
    public ResponseEntity<ApiResponse<List<String>>> cities() {
        return ResponseEntity.ok(ApiResponse.success(preferences.cities()));
    }

    @PutMapping
    @Operation(summary = "Replace my travel preferences",
            description = "All fields are optional. Omitted or null fields are cleared. Use {} to clear all choices.")
    public ResponseEntity<ApiResponse<UserPreferenceResponse>> replaceMyPreferences(
            @Valid @RequestBody UpdatePreferencesRequest request) {
        return ResponseEntity.ok(ApiResponse.success(preferences.replaceMyPreferences(request)));
    }
}
