package com.travelplatform.service.gateway;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

/**
 * Wire DTOs matching the JSON payloads returned by LiteAPI / Nuitée Connect.
 * Kept package-private so provider-specific shapes never leak outside the gateway.
 */
final class LiteApiModels {

    private LiteApiModels() {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RatesResponse(List<HotelRates> data, List<HotelMeta> hotels, Boolean sandbox) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record HotelRates(String hotelId, List<RoomType> roomTypes) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RoomType(String offerId, String roomTypeId, List<Rate> rates) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Rate(
            String name,
            String boardType,
            String boardName,
            Integer maxOccupancy,
            RetailRate retailRate,
            CancellationPolicies cancellationPolicies
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RetailRate(List<Amount> total) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Amount(Double amount, String currency) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CancellationPolicies(List<CancelPolicyInfo> cancelPolicyInfos, String refundableTag) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CancelPolicyInfo(String cancelTime, Double amount, String currency, String type) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record StaticHotelsResponse(List<StaticHotel> data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record StaticHotel(String id, List<Integer> facilityIds) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record FacilityMap(Map<String, String> facilities) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record StaticContentResponse(StaticContent data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record StaticContent(String id,
                         String name,
                         String city,
                         String country,
                         String address,
                         String starRating,
                         Location location,
                         String rating,
                         String reviewCount,
                         @JsonProperty("main_photo") String mainPhoto,
                         String thumbnail,
                         String hotelDescription,
                         List<Image> hotelImages,
                         List<Poi> poi) {
        StaticContent(String id, String hotelDescription, List<Image> hotelImages, List<Poi> poi) {
            this(id, null, null, null, null, null, null, null, null, null, null,
                    hotelDescription, hotelImages, poi);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Location(Double latitude, Double longitude) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Image(String url, String caption, Integer order, Boolean defaultImage) {
        Image(String url, String caption, Integer order) {
            this(url, caption, order, null);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Poi(String name, String category, Double distanceKm) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record HotelMeta(
            String id,
            String name,
            String address,
            @JsonProperty("city_name") String cityName,
            @JsonProperty("country_code") String countryCode,
            String stars,
            String rating,
            @JsonProperty("review_count") String reviewCount,
            @JsonProperty("main_photo") String mainPhoto,
            String thumbnail,
            Double latitude,
            Double longitude
    ) {
        HotelMeta(String id, String name, String address, String cityName, String countryCode,
                  String stars, String rating, String reviewCount, String mainPhoto, String thumbnail) {
            this(id, name, address, cityName, countryCode, stars, rating, reviewCount,
                    mainPhoto, thumbnail, null, null);
        }
    }
}
