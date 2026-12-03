package com.travelplatform.dto.request;

/**
 * Sort orders the hotel search supports (FR-11). Price is the nightly price, so
 * stays of different lengths are comparable; rating is the average of our own
 * reviews, which is the only rating we own.
 */
public enum HotelSortOption {
    PRICE_ASC,
    PRICE_DESC,
    RATING_DESC,
    STARS_DESC,
    NAME_ASC
}
