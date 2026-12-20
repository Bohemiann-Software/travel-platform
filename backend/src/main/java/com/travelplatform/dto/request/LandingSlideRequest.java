package com.travelplatform.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** What an admin writes for a slide of the opening page. */
public record LandingSlideRequest(
        @Size(max = 60) String badge,
        @NotBlank @Size(max = 160) String title,
        @Size(max = 600) String body,
        @NotBlank @Size(max = 500) @Pattern(regexp = "^(https?://|/uploads/)\\S+$",
                message = "The picture must be an uploaded picture or an http(s) address") String imageUrl,
        @Size(max = 200) String imageAlt,
        @Size(max = 60) String ctaLabel,
        @Size(max = 300) @Pattern(regexp = "^(/|https?://)\\S*$",
                message = "The link must start with / or http(s)://") String ctaLink,
        @Min(0) Integer displayOrder,
        Boolean active) {
}
