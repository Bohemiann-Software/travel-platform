package com.travelplatform.service.recommendation;

import java.util.Set;

/**
 * What the recommender knows about a hotel (ER: hotels, hotel_amenities). Plain data, no JPA.
 *
 * @param priceLevel 1-5 ({@code hotels.price_level}), or null if unknown
 * @param stars      1-5, or null if unknown
 */
public record HotelFeatures(long id, String city, Integer priceLevel, Integer stars, Set<String> amenityCodes) {

    public HotelFeatures {
        amenityCodes = amenityCodes == null ? Set.of() : Set.copyOf(amenityCodes);
    }
}
