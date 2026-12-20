package com.travelplatform.controller;

import com.travelplatform.dto.response.ApiResponse;
import com.travelplatform.service.UploadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "Admin Uploads", description = "Picture upload for packages and slides")
public class AdminUploadController {

    private final UploadService uploadService;

    /** The admin's pictures (hotels, activities, slides). */
    @PostMapping(value = "/admin/uploads", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Upload a picture; the answer holds the address it is served from")
    public ResponseEntity<ApiResponse<Map<String, String>>> upload(@RequestParam("file") MultipartFile file) {
        return stored(file);
    }

    /** A signed-in traveller's pictures, for the activities of their own package. */
    @PostMapping(value = "/uploads", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload a picture as a signed-in user")
    public ResponseEntity<ApiResponse<Map<String, String>>> uploadAsUser(@RequestParam("file") MultipartFile file) {
        return stored(file);
    }

    private ResponseEntity<ApiResponse<Map<String, String>>> stored(MultipartFile file) {
        String url = uploadService.store(file);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(Map.of("url", url)));
    }
}
