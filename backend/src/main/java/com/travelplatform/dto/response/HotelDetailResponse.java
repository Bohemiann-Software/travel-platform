package com.travelplatform.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

/** A hotel with every room option available for the requested stay (FR-12). */
@Getter
@Builder
public class HotelDetailResponse {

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
    private String mainPhotoUrl;
    private String thumbnailUrl;

    private RatingResponse ourRating;
    private Double providerRating;
    private Integer providerReviewCount;

    private List<String> amenities;

    /** Plain text; the provider's HTML is stripped at the gateway. */
    private String description;

    /** Gallery, in the provider's own order, first picture first. */
    private List<HotelImageResponse> images;

    /** What is near the hotel, nearest first. */
    private List<LandmarkResponse> landmarks;

    /** Room options, cheapest first. */
    private List<HotelOfferResponse> rooms;

    private long nights;

    private boolean fallbackData;
}
