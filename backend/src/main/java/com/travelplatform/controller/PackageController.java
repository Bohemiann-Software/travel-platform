package com.travelplatform.controller;

import com.travelplatform.dto.request.PackageRequest;
import com.travelplatform.dto.response.ApiResponse;
import com.travelplatform.dto.response.PackageResponse;
import com.travelplatform.service.PackageService;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/packages")
@RequiredArgsConstructor
@Tag(name = "Travel Packages", description = "Browse and manage travel packages")
public class PackageController {

    private final PackageService packageService;

    @GetMapping
    @Operation(summary = "Search active packages")
    public ResponseEntity<ApiResponse<List<PackageResponse>>> search(
            @RequestParam(required = false) String destination,
            @RequestParam(required = false) String keyword) {
        return ResponseEntity.ok(ApiResponse.success(packageService.search(destination, keyword)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get an active package")
    public ResponseEntity<ApiResponse<PackageResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(packageService.getById(id)));
    }

    @GetMapping("/{id}/component-costs")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<com.travelplatform.entity.PackageCostSnapshot>> getComponentCosts(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(packageService.getComponentCosts(id)));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a package")
    public ResponseEntity<ApiResponse<PackageResponse>> create(@Valid @RequestBody PackageRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(packageService.create(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update a package")
    public ResponseEntity<ApiResponse<PackageResponse>> update(
            @PathVariable Long id,
            @Valid @RequestBody PackageRequest request) {
        return ResponseEntity.ok(ApiResponse.success(packageService.update(id, request)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Deactivate a package")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long id) {
        packageService.delete(id);
        return ResponseEntity.ok(ApiResponse.success("Package deactivated", null));
    }
}
