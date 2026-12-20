package com.travelplatform.mapper;

import com.travelplatform.dto.response.ItineraryItemResponse;
import com.travelplatform.dto.response.TripDayResponse;
import com.travelplatform.dto.response.TripResponse;
import com.travelplatform.entity.ItineraryItem;
import com.travelplatform.entity.Trip;
import com.travelplatform.entity.TripDay;
import org.springframework.stereotype.Component;

import java.util.Comparator;

@Component
public class ItineraryMapper {

    public TripResponse toResponse(Trip trip) {
        return TripResponse.builder()
                .id(trip.getId())
                .title(trip.getTitle())
                .destination(trip.getDestination())
                .startDate(trip.getStartDate())
                .endDate(trip.getEndDate())
                .days(trip.getDays().stream()
                        .sorted(Comparator.comparing(TripDay::getDayNumber))
                        .map(this::toResponse)
                        .toList())
                .build();
    }

    public TripDayResponse toResponse(TripDay day) {
        return TripDayResponse.builder()
                .id(day.getId())
                .dayNumber(day.getDayNumber())
                .dayDate(day.getDayDate())
                .items(day.getItems().stream()
                        .sorted(Comparator.comparing(ItineraryItem::getPosition))
                        .map(this::toResponse)
                        .toList())
                .build();
    }

    public ItineraryItemResponse toResponse(ItineraryItem item) {
        return ItineraryItemResponse.builder()
                .id(item.getId())
                .itemType(item.getItemType())
                .bookingId(item.getBookingId())
                .hotelId(item.getHotelId())
                .activityId(item.getActivityId())
                .title(item.getTitle())
                .startTime(item.getStartTime())
                .notes(item.getNotes())
                .bookingDraft(item.getBookingDraft())
                .position(item.getPosition())
                .build();
    }
}
