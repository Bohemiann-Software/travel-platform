package com.travelplatform.service.gateway.model;

import java.util.List;

/**
 * The descriptive part of a hotel: the text, the photographs and what is near
 * it. It is separate from {@link HotelOffer} because it comes from a different
 * provider endpoint and has a different life: an offer is only true for one
 * stay, while the description and the photographs of a hotel are the same
 * whoever asks and whenever.
 *
 * It is also optional. Nothing on the detail page breaks without it, which is
 * why {@link com.travelplatform.service.gateway.HotelProvider#contentFor} may
 * return nothing and why a failure to fetch it never fails the page.
 */
public record HotelContent(String description,
                           List<HotelImage> images,
                           List<Landmark> landmarks,
                           HotelProfile profile) {

    public HotelContent {
        images = images == null ? List.of() : List.copyOf(images);
        landmarks = landmarks == null ? List.of() : List.copyOf(landmarks);
    }

    public HotelContent(String description,
                        List<HotelImage> images,
                        List<Landmark> landmarks) {
        this(description, images, landmarks, null);
    }

    public static HotelContent empty() {
        return new HotelContent(null, List.of(), List.of(), null);
    }

    /**
     * Static hotel profile fields returned by the content endpoint. Used to
     * populate detail metadata when a single-hotel rates query omits the
     * {@code hotels} block.
     */
    public record HotelProfile(String name,
                               String city,
                               String countryCode,
                               String address,
                               Short stars,
                               Double providerRating,
                               Integer providerReviewCount,
                               String mainPhotoUrl,
                               String thumbnailUrl,
                               Double latitude,
                               Double longitude) {
    }

    /**
     * One photograph. The caption is the provider's own word for what is in
     * the picture ("building", "lobby"), which becomes the alt text, so a
     * gallery is still usable without seeing it.
     */
    public record HotelImage(String url, String caption) {
    }

    /**
     * Something near the hotel and how far away it is. The design flow shows
     * one of these under the hotel name ("0.3 km from the centre"); the detail
     * page shows a few.
     */
    public record Landmark(String name, String category, Double distanceKm) {
    }
}
