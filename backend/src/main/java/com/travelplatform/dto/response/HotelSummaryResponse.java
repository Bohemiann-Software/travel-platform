package com.travelplatform.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

/** One row of the hotel search result (FR-10, FR-12). */
@Getter
@Builder
public class HotelSummaryResponse {

    /** Our own identifier, set only for hotels already stored locally. */
    private Long hotelId;

    private String source;
    private String externalId;
    private String name;
    private String city;
    private String countryCode;
    private String address;

    /** Where the hotel is; null when the provider does not say. */
    private Double latitude;
    private Double longitude;
    private Short stars;

    /** 1 to 5, computed within this result set (ER v1.3, decision 20). */
    private Short priceLevel;

    private String mainPhotoUrl;
    private String thumbnailUrl;

    /** Average of our own reviews; always labelled separately in the UI. */
    private RatingResponse ourRating;

    /** The provider's own guest score, on the provider's own scale. */
    private Double providerRating;

    private Integer providerReviewCount;

    private List<String> amenities;

    private HotelOfferResponse offer;
}
