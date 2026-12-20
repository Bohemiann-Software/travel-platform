package com.travelplatform.mapper;

import com.travelplatform.service.gateway.model.HotelContent;
import com.travelplatform.dto.response.HotelImageResponse;
import com.travelplatform.dto.response.LandmarkResponse;
import com.travelplatform.dto.response.HotelDetailResponse;
import com.travelplatform.dto.response.HotelOfferResponse;
import com.travelplatform.dto.response.HotelSummaryResponse;
import com.travelplatform.dto.response.RatingResponse;
import com.travelplatform.entity.Amenity;
import com.travelplatform.entity.Hotel;
import com.travelplatform.service.gateway.model.HotelOffer;
import com.travelplatform.service.gateway.model.RoomOffer;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Converts provider offers and hotel entities into the response DTOs.
 *
 * Amenity codes are passed in rather than read from the offer, because some
 * providers serve availability and facilities from different endpoints, so the
 * service decides when to look them up.
 */
@Component
public class HotelMapper {

    public HotelOfferResponse toOfferResponse(RoomOffer room, long nights) {
        if (room == null) {
            return null;
        }
        return HotelOfferResponse.builder()
                .offerId(room.offerId())
                .roomName(room.roomName())
                .boardType(room.boardType())
                .boardName(room.boardName())
                .maxOccupancy(room.maxOccupancy())
                .nightlyAmount(room.nightlyAmount(nights))
                .totalAmount(room.totalAmount())
                .currency(room.currency())
                .refundable(room.refundable())
                .freeCancellationUntil(room.freeCancellationUntil())
                .build();
    }

    public HotelSummaryResponse toSummaryResponse(HotelOffer offer,
                                                  Long hotelId,
                                                  Short priceLevel,
                                                  RatingResponse ourRating,
                                                  Set<String> amenityCodes,
                                                  long nights) {
        return HotelSummaryResponse.builder()
                .hotelId(hotelId)
                .source(offer.source())
                .externalId(offer.externalId())
                .name(offer.name())
                .city(offer.city())
                .countryCode(offer.country())
                .address(offer.address())
                .latitude(offer.latitude())
                .longitude(offer.longitude())
                .stars(offer.stars())
                .priceLevel(priceLevel)
                .mainPhotoUrl(offer.mainPhotoUrl())
                .thumbnailUrl(offer.thumbnailUrl())
                .ourRating(ourRating)
                .providerRating(offer.providerRating())
                .providerReviewCount(offer.providerReviewCount())
                .amenities(sortedCodes(amenityCodes))
                .offer(toOfferResponse(offer.room(), nights))
                .build();
    }

    public HotelDetailResponse toDetailResponse(HotelOffer offer,
                                                Long hotelId,
                                                RatingResponse ourRating,
                                                Set<String> amenityCodes,
                                                List<HotelOfferResponse> rooms,
                                                HotelContent content,
                                                long nights,
                                                boolean fallbackData) {
        HotelContent safeContent = content == null ? HotelContent.empty() : content;
        return HotelDetailResponse.builder()
                .hotelId(hotelId)
                .source(offer.source())
                .externalId(offer.externalId())
                .name(offer.name())
                .city(offer.city())
                .countryCode(offer.country())
                .address(offer.address())
                .latitude(offer.latitude())
                .longitude(offer.longitude())
                .stars(offer.stars())
                .mainPhotoUrl(offer.mainPhotoUrl())
                .thumbnailUrl(offer.thumbnailUrl())
                .ourRating(ourRating)
                .providerRating(offer.providerRating())
                .providerReviewCount(offer.providerReviewCount())
                .amenities(sortedCodes(amenityCodes))
                .rooms(rooms)
                .description(safeContent.description())
                .images(safeContent.images().stream()
                        .map(image -> HotelImageResponse.builder()
                                .url(image.url())
                                .caption(image.caption())
                                .build())
                        .toList())
                .landmarks(safeContent.landmarks().stream()
                        .map(landmark -> LandmarkResponse.builder()
                                .name(landmark.name())
                                .category(landmark.category())
                                .distanceKm(landmark.distanceKm())
                                .build())
                        .toList())
                .nights(nights)
                .fallbackData(fallbackData)
                .build();
    }

    /** A stored hotel without any offer, for the modules that only need the record. */
    public HotelSummaryResponse toSummaryResponse(Hotel hotel, RatingResponse ourRating) {
        return HotelSummaryResponse.builder()
                .hotelId(hotel.getId())
                .source(hotel.getSource())
                .externalId(hotel.getExternalId())
                .name(hotel.getName())
                .city(hotel.getCity())
                .countryCode(hotel.getCountry())
                .address(hotel.getAddress())
                .stars(hotel.getStars())
                .priceLevel(hotel.getPriceLevel())
                .mainPhotoUrl(hotel.getMainPhotoUrl())
                .thumbnailUrl(hotel.getThumbnailUrl())
                .ourRating(ourRating)
                .amenities(hotel.getAmenities().stream()
                        .map(Amenity::getCode)
                        .sorted()
                        .toList())
                .build();
    }

    private List<String> sortedCodes(Set<String> codes) {
        return codes == null ? List.of() : codes.stream().sorted(Comparator.naturalOrder()).toList();
    }
}
