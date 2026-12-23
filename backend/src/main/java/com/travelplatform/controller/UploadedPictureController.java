package com.travelplatform.controller;

import com.travelplatform.entity.UploadedPicture;
import com.travelplatform.service.UploadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.TimeUnit;

/** Serves the uploaded pictures. A name is never used twice, so a browser may keep a picture for long. */
@RestController
@RequiredArgsConstructor
@Tag(name = "Uploaded pictures")
public class UploadedPictureController {

    private final UploadService uploadService;

    @GetMapping(UploadService.URL_PREFIX + "{name}")
    @Operation(summary = "An uploaded picture")
    public ResponseEntity<byte[]> picture(@PathVariable String name) {
        UploadedPicture picture = uploadService.load(name);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(picture.getContentType()))
                .cacheControl(CacheControl.maxAge(30, TimeUnit.DAYS).cachePublic())
                .body(picture.getData());
    }
}
