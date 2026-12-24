package com.travelplatform.service.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.travelplatform.service.gateway.model.FlightConditions;
import com.travelplatform.service.gateway.model.FlightOffer;
import com.travelplatform.service.gateway.model.FlightSegment;
import com.travelplatform.service.gateway.model.FlightSlice;


import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * Converts Duffel JSON (offer request and offer responses) into normalized flight offers.
 * Duffel gives segment times as local airport time without an offset, so they are
 * converted to UTC with the IANA time zone of the airport that Duffel sends with each segment.
 * Also used by the mock provider, whose sample files are real Duffel responses.
 */
public class DuffelOfferMapper {

    private final String providerName;

    public DuffelOfferMapper(String providerName) {
        this.providerName = providerName;
    }

    /** Maps a full offer request response: {"data": {"offers": [...]}}. */
    public List<FlightOffer> mapOffers(JsonNode root) {
        JsonNode offers = root.path("data").path("offers");
        if (!offers.isArray()) {
            throw new ProviderUnavailableException("Unexpected response from the flight provider");
        }
        List<FlightOffer> result = new ArrayList<>();
        for (JsonNode offer : offers) {
            result.add(mapOffer(offer));
        }
        return result;
    }

    /** How many travellers the offer is priced for, or null when the answer does not list them. */
    private static Integer passengerCount(JsonNode offer) {
        int count = offer.path("passengers").size();
        return count > 0 ? count : null;
    }

    /** Maps a single offer object (the content of "data" in a get-offer response). */
    public FlightOffer mapOffer(JsonNode offer) {
        try {
            List<FlightSlice> slices = new ArrayList<>();
            for (JsonNode slice : offer.path("slices")) {
                slices.add(mapSlice(slice));
            }
            return new FlightOffer(
                    required(offer, "id"),
                    providerName,
                    required(offer.path("owner"), "name"),
                    required(offer.path("owner"), "iata_code"),
                    new BigDecimal(required(offer, "total_amount")),
                    optionalAmount(offer, "base_amount"),
                    optionalAmount(offer, "tax_amount"),
                    required(offer, "total_currency"),
                    Instant.parse(required(offer, "expires_at")),
                    List.copyOf(slices),
                    mapConditions(offer),
                    passengerCount(offer));
        } catch (DateTimeException | NumberFormatException ex) {
            throw new ProviderUnavailableException("Unexpected data in the flight provider response", ex);
        }
    }

    /**
     * Baggage is counted per segment on the first passenger (all passengers of one
     * search are adults on the same fare), and the lowest count over all segments is
     * kept: a bag that is only included on one leg of a connection is not included.
     */
    private FlightConditions mapConditions(JsonNode offer) {
        int checked = Integer.MAX_VALUE;
        int carryOn = Integer.MAX_VALUE;
        for (JsonNode slice : offer.path("slices")) {
            for (JsonNode segment : slice.path("segments")) {
                JsonNode baggages = segment.path("passengers").path(0).path("baggages");
                checked = Math.min(checked, bagCount(baggages, "checked"));
                carryOn = Math.min(carryOn, bagCount(baggages, "carry_on"));
            }
        }
        JsonNode conditions = offer.path("conditions");
        JsonNode change = conditions.path("change_before_departure");
        JsonNode refund = conditions.path("refund_before_departure");
        return new FlightConditions(
                checked == Integer.MAX_VALUE ? 0 : checked,
                carryOn == Integer.MAX_VALUE ? 0 : carryOn,
                optionalBoolean(change, "allowed"),
                optionalAmount(change, "penalty_amount"),
                optionalBoolean(refund, "allowed"),
                optionalAmount(refund, "penalty_amount"));
    }

    private static int bagCount(JsonNode baggages, String type) {
        int count = 0;
        for (JsonNode bag : baggages) {
            if (type.equals(bag.path("type").asText())) {
                count += bag.path("quantity").asInt(0);
            }
        }
        return count;
    }

    private static Boolean optionalBoolean(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isBoolean() ? value.asBoolean() : null;
    }

    private FlightSlice mapSlice(JsonNode slice) {
        List<FlightSegment> segments = new ArrayList<>();
        for (JsonNode segment : slice.path("segments")) {
            segments.add(mapSegment(segment));
        }
        if (segments.isEmpty()) {
            throw new ProviderUnavailableException("Flight slice without segments in the provider response");
        }
        FlightSegment first = segments.get(0);
        FlightSegment last = segments.get(segments.size() - 1);
        String durationText = slice.path("duration").asText("");
        Duration duration = durationText.isBlank()
                ? Duration.between(first.departingAt(), last.arrivingAt())
                : Duration.parse(durationText);
        return new FlightSlice(first.originCode(), last.destinationCode(), duration, List.copyOf(segments));
    }

    private FlightSegment mapSegment(JsonNode segment) {
        JsonNode origin = segment.path("origin");
        JsonNode destination = segment.path("destination");
        String originZone = required(origin, "time_zone");
        String destinationZone = required(destination, "time_zone");
        JsonNode carrier = segment.path("marketing_carrier");
        String carrierCode = required(carrier, "iata_code");
        JsonNode aircraft = segment.path("aircraft").path("name");
        return new FlightSegment(
                required(origin, "iata_code"),
                originZone,
                required(destination, "iata_code"),
                destinationZone,
                toUtc(required(segment, "departing_at"), originZone),
                toUtc(required(segment, "arriving_at"), destinationZone),
                required(carrier, "name"),
                carrierCode,
                carrierCode + required(segment, "marketing_carrier_flight_number"),
                aircraft.isTextual() ? aircraft.asText() : null);
    }

    private static Instant toUtc(String localDateTime, String zone) {
        return LocalDateTime.parse(localDateTime).atZone(ZoneId.of(zone)).toInstant();
    }

    private static String required(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull() || value.asText().isBlank()) {
            throw new ProviderUnavailableException("Missing '" + field + "' in the flight provider response");
        }
        return value.asText();
    }

    private static BigDecimal optionalAmount(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? null : new BigDecimal(value.asText());
    }
}
