package com.travelplatform.mapper;

import com.travelplatform.dto.request.PackageRequest;
import com.travelplatform.dto.response.HotelSummaryResponse;
import com.travelplatform.dto.response.PackageResponse;
import com.travelplatform.entity.TravelPackage;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;

@Component
public class PackageMapper {

    public TravelPackage toEntity(PackageRequest request) {
        return TravelPackage.builder()
                .title(request.getTitle().trim())
                .destination(request.getDestination().trim())
                .description(request.getDescription())
                .durationDays(request.getDurationDays())
                .pricePerPerson(request.getPricePerPerson())
                .currency(request.getCurrency())
                .flightOrigin(request.getFlightOrigin())
                .flightDestination(request.getFlightDestination())
                .airline(request.getAirline())
                .active(true)
                .hotels(new LinkedHashSet<>())
                .activities(new LinkedHashSet<>())
                .build();
    }

    public void updateEntity(TravelPackage travelPackage, PackageRequest request) {
        travelPackage.setTitle(request.getTitle().trim());
        travelPackage.setDestination(request.getDestination().trim());
        travelPackage.setDescription(request.getDescription());
        travelPackage.setDurationDays(request.getDurationDays());
        travelPackage.setPricePerPerson(request.getPricePerPerson());
        travelPackage.setCurrency(request.getCurrency());
        travelPackage.setFlightOrigin(request.getFlightOrigin());
        travelPackage.setFlightDestination(request.getFlightDestination());
        travelPackage.setAirline(request.getAirline());
    }

    public PackageResponse toResponse(TravelPackage travelPackage) {
        return toResponse(travelPackage, Collections.emptyMap());
    }

    public PackageResponse toResponse(
            TravelPackage travelPackage,
            Map<Long, HotelSummaryResponse> hotelDetails) {
        return PackageResponse.builder()
                .id(travelPackage.getId())
                .title(travelPackage.getTitle())
                .destination(travelPackage.getDestination())
                .description(travelPackage.getDescription())
                .durationDays(travelPackage.getDurationDays())
                .pricePerPerson(travelPackage.getPricePerPerson())
                .currency(travelPackage.getCurrency())
                .flightOrigin(travelPackage.getFlightOrigin())
                .flightDestination(travelPackage.getFlightDestination())
                .airline(travelPackage.getAirline())
                .hotels(travelPackage.getHotels() == null
                        ? Collections.emptyList()
                        : travelPackage.getHotels().stream()
                                .map(hotel -> {
                                    HotelSummaryResponse details = hotelDetails.get(hotel.getHotelId());
                                    return PackageResponse.Hotel.builder()
                                            .hotelId(hotel.getHotelId())
                                            .name(details == null ? null : details.getName())
                                            .nights(hotel.getNights())
                                            .build();
                                })
                                .toList())
                .activities(travelPackage.getActivities() == null
                        ? Collections.emptyList()
                        : travelPackage.getActivities().stream()
                                .map(activity -> PackageResponse.Activity.builder()
                                        .activityId(activity.getActivityId())
                                        .dayNumber(activity.getDayNumber())
                                        .build())
                                .toList())
                .build();
    }
}
