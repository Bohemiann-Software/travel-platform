package com.travelplatform.dto.response;

public record LandingSlideResponse(
        Long id,
        String badge,
        String title,
        String body,
        String imageUrl,
        String imageAlt,
        String ctaLabel,
        String ctaLink,
        int displayOrder,
        boolean active) {
}
