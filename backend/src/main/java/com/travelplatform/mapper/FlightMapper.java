package com.travelplatform.mapper;

import com.travelplatform.dto.response.FlightConditionsResponse;
import com.travelplatform.dto.response.FlightOfferResponse;
import com.travelplatform.dto.response.FlightSegmentResponse;
import com.travelplatform.dto.response.FlightSliceResponse;
import com.travelplatform.service.gateway.model.FlightConditions;
import com.travelplatform.service.gateway.model.FlightOffer;
import com.travelplatform.service.gateway.model.FlightSegment;
import com.travelplatform.service.gateway.model.FlightSlice;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * Converts provider flight offers into response DTOs. Times are kept in UTC and the
 * local airport times are derived from the time zone each segment carries.
 */
@Component
public class FlightMapper {

    public FlightOfferResponse toOfferResponse(FlightOffer offer, int passengers) {
        List<FlightSliceResponse> slices = offer.slices().stream().map(this::toSliceResponse).toList();
        return new FlightOfferResponse(
                offer.offerId(),
                offer.provider(),
                carrierName(offer),
                carrierCode(offer),
                offer.totalAmount(),
                pricePerPassenger(offer, passengers),
                offer.currency(),
                offer.expiresAt(),
                totalDuration(offer).toMinutes(),
                maxStops(offer),
                slices,
                toConditionsResponse(offer.conditions()),
                offer.passengerCount());
    }

    /**
     * The airline a traveller sees on the row: the marketing carrier of the first segment of the
     * outbound flight, for example Turkish Airlines for TK 1759. It can differ from the airline that
     * owns the offer, because airlines in one group sell each other's flights.
     */
    public String carrierName(FlightOffer offer) {
        return firstSegment(offer).carrierName();
    }

    public String carrierCode(FlightOffer offer) {
        return firstSegment(offer).carrierCode();
    }

    private static FlightSegment firstSegment(FlightOffer offer) {
        return offer.slices().get(0).segments().get(0);
    }

    /**
     * The offer total divided by everyone who travels (adults, children and infants), to the cent.
     * It is an average: children and infants usually pay less than an adult, so it is a guide for
     * comparing offers, and {@code totalAmount} stays the price to pay.
     */
    public BigDecimal pricePerPassenger(FlightOffer offer, int passengers) {
        return offer.totalAmount().divide(BigDecimal.valueOf(Math.max(1, passengers)), 2, RoundingMode.HALF_UP);
    }

    /** Travel time of all legs added together (waiting between two legs of a round trip is not counted). */
    public Duration totalDuration(FlightOffer offer) {
        Duration total = Duration.ZERO;
        for (FlightSlice slice : offer.slices()) {
            total = total.plus(slice.duration());
        }
        return total;
    }

    /** Most stops on any leg of the journey. */
    public int maxStops(FlightOffer offer) {
        return offer.slices().stream().mapToInt(FlightSlice::stops).max().orElse(0);
    }

    /** Local time of the first departure at the departure airport, for the time-of-day filter. */
    public LocalDateTime firstDepartureLocal(FlightOffer offer) {
        FlightSegment first = firstSegment(offer);
        return localTime(first.departingAt(), first.originTimeZone());
    }

    private FlightSliceResponse toSliceResponse(FlightSlice slice) {
        List<FlightSegmentResponse> segments = slice.segments().stream().map(this::toSegmentResponse).toList();
        FlightSegmentResponse first = segments.get(0);
        FlightSegmentResponse last = segments.get(segments.size() - 1);
        List<String> stopAirports = new ArrayList<>();
        for (int i = 0; i < slice.segments().size() - 1; i++) {
            stopAirports.add(slice.segments().get(i).destinationCode());
        }
        return new FlightSliceResponse(
                slice.originCode(),
                slice.destinationCode(),
                first.departingAt(),
                last.arrivingAt(),
                first.departingAtLocal(),
                last.arrivingAtLocal(),
                slice.duration().toMinutes(),
                slice.stops(),
                List.copyOf(stopAirports),
                segments);
    }

    private FlightSegmentResponse toSegmentResponse(FlightSegment segment) {
        return new FlightSegmentResponse(
                segment.originCode(),
                segment.originTimeZone(),
                segment.destinationCode(),
                segment.destinationTimeZone(),
                segment.departingAt(),
                segment.arrivingAt(),
                localTime(segment.departingAt(), segment.originTimeZone()),
                localTime(segment.arrivingAt(), segment.destinationTimeZone()),
                segment.carrierName(),
                segment.carrierCode(),
                segment.flightNumber(),
                segment.aircraft());
    }

    private FlightConditionsResponse toConditionsResponse(FlightConditions conditions) {
        FlightConditions source = conditions == null ? FlightConditions.unknown() : conditions;
        return new FlightConditionsResponse(
                source.checkedBags(),
                source.carryOnBags(),
                source.changeAllowed(),
                source.changePenalty(),
                source.refundAllowed(),
                source.refundPenalty());
    }

    private static LocalDateTime localTime(java.time.Instant instant, String timeZone) {
        return LocalDateTime.ofInstant(instant, ZoneId.of(timeZone));
    }
}
