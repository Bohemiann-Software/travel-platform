package com.travelplatform.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

/** A hotel with every room option available for the requested stay (FR-15). */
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
    private Short stars;
    private String mainPhotoUrl;
    private String thumbnailUrl;

    private RatingResponse ourRating;
    private Double providerRating;
    private Integer providerReviewCount;

    private List<String> amenities;

    /** Room options, cheapest first. */
    private List<HotelOfferResponse> rooms;

    private long nights;

    private boolean fallbackData;
}
