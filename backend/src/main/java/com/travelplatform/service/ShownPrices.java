package com.travelplatform.service;

import com.travelplatform.service.gateway.model.HotelOffer;
import com.travelplatform.service.gateway.model.HotelSearchQuery;
import com.travelplatform.dto.response.FlightOfferResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What this server has shown to travellers lately. A booking is priced from it, so the amount charged is the one on
 * the screen: providers price an offer anew every time they are asked. Only live provider offers are put here.
 * It is kept in memory; after a restart, or once an entry is old, the booking asks the provider again.
 */
@Component
public class ShownPrices {

    private static final Duration KEPT_FOR = Duration.ofMinutes(30);
    private static final int PRUNE_THRESHOLD = 5_000;

    private final Clock clock;
    private final Map<String, Entry<FlightOfferResponse>> flights = new ConcurrentHashMap<>();
    private final Map<String, Entry<HotelOffer>> rooms = new ConcurrentHashMap<>();

    @Autowired
    public ShownPrices() {
        this(Clock.systemUTC());
    }

    ShownPrices(Clock clock) {
        this.clock = clock;
    }

    public void flight(FlightOfferResponse offer) {
        if (offer.passengerCount() == null || offer.totalAmount() == null) {
            return;
        }
        keep(flights, flightKey(offer.offerId(), offer.passengerCount(), offer.totalAmount(), offer.currency()), offer);
    }

    /** The offer as it was shown at exactly this price, unless its fare has run out since. */
    public Optional<FlightOfferResponse> flight(String offerId, int passengers, BigDecimal amount, String currency) {
        Instant now = clock.instant();
        Entry<FlightOfferResponse> entry = flights.get(flightKey(offerId, passengers, amount, currency));
        return Optional.ofNullable(entry)
                .filter(found -> found.until().isAfter(now))
                .map(Entry::value)
                .filter(offer -> offer.expiresAt() == null || offer.expiresAt().isAfter(now));
    }

    public void rooms(String externalId, HotelSearchQuery stay, List<HotelOffer> offers) {
        for (HotelOffer offer : offers) {
            if (offer.room() == null || offer.room().totalAmount() == null) {
                continue;
            }
            // a newer rate of the same room at the same price replaces the older one
            keep(rooms, stayKey(externalId, stay) + String.join("|", String.valueOf(offer.room().roomName()),
                    String.valueOf(offer.room().boardType()), String.valueOf(offer.room().refundable()),
                    offer.room().totalAmount().stripTrailingZeros().toPlainString()), offer);
        }
    }

    public List<HotelOffer> rooms(String externalId, HotelSearchQuery stay) {
        Instant now = clock.instant();
        String prefix = stayKey(externalId, stay);
        return rooms.entrySet().stream()
                .filter(entry -> entry.getKey().startsWith(prefix) && entry.getValue().until().isAfter(now))
                .map(entry -> entry.getValue().value())
                .toList();
    }

    private <T> void keep(Map<String, Entry<T>> map, String key, T value) {
        Instant now = clock.instant();
        if (map.size() >= PRUNE_THRESHOLD) {
            map.values().removeIf(entry -> !entry.until().isAfter(now));
        }
        map.put(key, new Entry<>(value, now.plus(KEPT_FOR)));
    }

    private static String flightKey(String offerId, int passengers, BigDecimal amount, String currency) {
        return String.join("|", offerId, String.valueOf(passengers),
                amount.stripTrailingZeros().toPlainString(), Objects.toString(currency, "").toUpperCase(Locale.ROOT));
    }

    private static String stayKey(String externalId, HotelSearchQuery stay) {
        return String.join("|", externalId.toLowerCase(Locale.ROOT), String.valueOf(stay.checkIn()),
                String.valueOf(stay.checkOut()), String.valueOf(stay.adults()), String.valueOf(stay.rooms()),
                Objects.toString(stay.currency(), "").toUpperCase(Locale.ROOT)) + "|";
    }

    private record Entry<T>(T value, Instant until) {
    }
}
