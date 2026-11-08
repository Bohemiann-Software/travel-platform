package com.travelplatform.controller;

import com.travelplatform.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Health check endpoint for container liveness and cloud monitoring.
 */
@RestController
@RequestMapping("/api/v1/health")
@Tag(name = "Health Check", description = "Liveness probe for cloud deployments")
public class HealthController {

    @GetMapping
    @Operation(summary = "Service Health Status", description = "Returns service health and status")
    public ResponseEntity<ApiResponse<Map<String, String>>> checkHealth() {
        return ResponseEntity.ok(ApiResponse.success(
                "Service is running healthy",
                Map.of(
                        "status", "UP",
                        "service", "travel-platform-backend",
                        "version", "1.0.0"
                )
        ));
    }
}
