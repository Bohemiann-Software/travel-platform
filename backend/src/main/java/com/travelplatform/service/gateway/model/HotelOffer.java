package com.travelplatform.service.gateway.model;

import java.util.Set;

/**
 * A hotel plus the room option a provider returned for the searched dates.
 * This is the single shape the hotels module works with, whichever provider
 * (or the mock) produced it.
 *
 * @param source              provider name, for example LITEAPI or MOCK
 * @param externalId          provider's own hotel identifier
 * @param name                hotel name
 * @param city                city name
 * @param country             country name or code as the provider gives it
 * @param address             street address, may be null
 * @param stars               official star rating, may be null
 * @param providerRating      the provider's own guest score; shown separately from our reviews
 * @param providerReviewCount how many reviews that score is based on
 * @param mainPhotoUrl        photo URL, may be null
 * @param thumbnailUrl        thumbnail URL, may be null
 * @param amenityCodes        amenity codes already mapped onto our reference list
 * @param room                the room option for this stay
 * @param latitude            where the hotel is, may be null when the provider does not say
 * @param longitude           where the hotel is, may be null when the provider does not say
 */
public record HotelOffer(
        String source,
        String externalId,
        String name,
        String city,
        String country,
        String address,
        Short stars,
        Double providerRating,
        Integer providerReviewCount,
        String mainPhotoUrl,
        String thumbnailUrl,
        Set<String> amenityCodes,
        RoomOffer room,
        Double latitude,
        Double longitude
) {
    public HotelOffer {
        amenityCodes = amenityCodes == null ? Set.of() : Set.copyOf(amenityCodes);
    }

    /** A hotel whose position is not known. */
    public HotelOffer(String source, String externalId, String name, String city, String country, String address,
                      Short stars, Double providerRating, Integer providerReviewCount, String mainPhotoUrl,
                      String thumbnailUrl, Set<String> amenityCodes, RoomOffer room) {
        this(source, externalId, name, city, country, address, stars, providerRating, providerReviewCount,
                mainPhotoUrl, thumbnailUrl, amenityCodes, room, null, null);
    }
}
