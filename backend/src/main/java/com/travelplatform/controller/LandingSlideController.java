package com.travelplatform.controller;

import com.travelplatform.dto.request.LandingSlideRequest;
import com.travelplatform.dto.response.ApiResponse;
import com.travelplatform.dto.response.LandingSlideResponse;
import com.travelplatform.service.LandingSlideService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@Tag(name = "Landing slides", description = "The slides at the top of the opening page")
public class LandingSlideController {

    private final LandingSlideService service;

    @GetMapping("/api/v1/landing/slides")
    @Operation(summary = "The active slides of the opening page, in order (public)")
    public ResponseEntity<ApiResponse<List<LandingSlideResponse>>> active() {
        return ResponseEntity.ok(ApiResponse.success(service.listActive()));
    }

    @GetMapping("/api/v1/admin/slides")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "All slides, also the hidden ones")
    public ResponseEntity<ApiResponse<List<LandingSlideResponse>>> all() {
        return ResponseEntity.ok(ApiResponse.success(service.listAll()));
    }

    @PostMapping("/api/v1/admin/slides")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<LandingSlideResponse>> create(@Valid @RequestBody LandingSlideRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(service.create(request)));
    }

    @PutMapping("/api/v1/admin/slides/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<LandingSlideResponse>> update(
            @PathVariable Long id, @Valid @RequestBody LandingSlideRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.update(id, request)));
    }

    @DeleteMapping("/api/v1/admin/slides/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
